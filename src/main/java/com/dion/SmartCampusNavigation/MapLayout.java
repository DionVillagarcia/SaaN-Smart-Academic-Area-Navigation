package com.dion.SmartCampusNavigation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Works out where every node and building goes from the pathway weights alone
 * (no x/y coordinates in any CSV).
 *
 * Every pathway says "TO is [N/E/S/W] of FROM, distance_m apart". Each one becomes an equation and the
 * whole set is solved by least squares, one axis at a time (x and y are independent):
 *
 *   along the direction : (the wall of TO facing FROM) - (the wall of FROM facing TO) = meters * pxPerMeter
 *   across the direction: center(TO) - center(FROM) = 0     (a road is a straight line; only a weak pull
 *                                                            when a building is on the end, because a road
 *                                                            may meet any point of a wall)
 *
 * so distance_m is the length of the VISIBLE road: junction to wall, or wall to wall between buildings.
 *
 * A building is a rectangle whose four walls are unknowns. The width/height in building.csv is only a
 * gentle preference (a weak equation), so a building stretches or shrinks when the weights around it say
 * it must (the Gym, for instance, ends up as tall as the 45 m road beside it).
 *
 * A campus is rarely perfectly consistent (some loops of roads don't close), so where the weights disagree
 * the error is shared out between the edges.
 */
final class MapLayout {

    private MapLayout() { }

    /** TO sits in direction dir (N/E/S/W) of FROM. meters == null means "work it out from the layout". */
    record Edge(String from, String to, Double meters, char dir) { }

    /**
     * centers   id -> {x, y}                      (every node)
     * rects     id -> {left, top, right, bottom}  (buildings only)
     * measured  the visible length each edge ended up with, in meters (parallel to the edge list)
     */
    record Result(Map<String, double[]> centers, Map<String, double[]> rects, List<Double> measured) { }

    private static final double LATERAL_WEAK = 0.02;   // across-the-road pull when a building is involved
    private static final double LATERAL_STRONG = 5;    // junction to junction: roads stay straight
    private static final double SIZE_PRIOR = 0.1;      // pull of the CSV width/height
    private static final double ANCHOR = 1e6;

    static Result solve(List<String> ids, Map<String, double[]> sizes, List<Edge> edges, double pxPerMeter) {
        // ---- pin nodes: plain dots whose every road is 0 m (the Gate). They are put between their neighbours.
        Set<String> pins = new HashSet<>();
        for (String id : ids) {
            if (sizes.containsKey(id)) {
                continue;
            }
            boolean any = false;
            boolean allZero = true;
            for (Edge e : edges) {
                if (e.from().equals(id) || e.to().equals(id)) {
                    any = true;
                    if (e.meters() == null || e.meters() != 0) {
                        allZero = false;
                    }
                }
            }
            if (any && allZero) {
                pins.add(id);
            }
        }

        // ---- unknowns, per axis: a dot has 1 (its position), a building has 2 (its two walls) ----
        Map<String, Integer> varX = new HashMap<>();   // index of the first variable of this node on the x axis
        Map<String, Integer> varY = new HashMap<>();
        int n = 0;
        for (String id : ids) {
            if (pins.contains(id)) {
                continue;
            }
            varX.put(id, n);
            varY.put(id, n);
            n += sizes.containsKey(id) ? 2 : 1;
        }
        double[][] nx = new double[n][n];
        double[][] ny = new double[n][n];
        double[] bx = new double[n];
        double[] by = new double[n];

        // size preference: (far wall) - (near wall) = size
        for (String id : ids) {
            double[] s = sizes.get(id);
            if (s != null && !pins.contains(id)) {
                eq(nx, bx, new int[]{varX.get(id) + 1, varX.get(id)}, new double[]{1, -1}, s[0], SIZE_PRIOR);
                eq(ny, by, new int[]{varY.get(id) + 1, varY.get(id)}, new double[]{1, -1}, s[1], SIZE_PRIOR);
            }
        }

        for (Edge e : edges) {
            if (!varX.containsKey(e.from()) || !varX.containsKey(e.to())) {
                continue;
            }
            boolean horizontal = e.dir() == 'E' || e.dir() == 'W';
            boolean vertical = e.dir() == 'N' || e.dir() == 'S';
            if (!horizontal && !vertical) {
                continue;
            }
            double sign = (e.dir() == 'E' || e.dir() == 'S') ? 1 : -1;
            double[][] along = horizontal ? nx : ny;
            double[] alongB = horizontal ? bx : by;
            double[][] across = horizontal ? ny : nx;
            double[] acrossB = horizontal ? by : bx;
            Map<String, Integer> alongVar = horizontal ? varX : varY;
            Map<String, Integer> acrossVar = horizontal ? varY : varX;

            if (e.meters() != null) {
                int fromWall = wall(alongVar, sizes, e.from(), sign > 0);   // wall of FROM facing TO
                int toWall = wall(alongVar, sizes, e.to(), sign < 0);       // wall of TO facing FROM
                eq(along, alongB, new int[]{toWall, fromWall}, new double[]{1, -1}, sign * e.meters() * pxPerMeter, 1.0);
            }

            double lateral = (sizes.containsKey(e.from()) || sizes.containsKey(e.to())) ? LATERAL_WEAK : LATERAL_STRONG;
            centerEq(across, acrossB, acrossVar, sizes, e.from(), e.to(), lateral);
        }

        // fix where the whole drawing sits (it floats freely otherwise)
        nx[0][0] += ANCHOR;
        ny[0][0] += ANCHOR;
        double[] xs = gauss(nx, bx);
        double[] ys = gauss(ny, by);

        // ---- read the answer back ----
        Map<String, double[]> centers = new HashMap<>();
        Map<String, double[]> rects = new HashMap<>();
        for (String id : ids) {
            if (pins.contains(id)) {
                continue;
            }
            int ix = varX.get(id);
            int iy = varY.get(id);
            if (sizes.containsKey(id)) {
                rects.put(id, new double[]{xs[ix], ys[iy], xs[ix + 1], ys[iy + 1]});
                centers.put(id, new double[]{(xs[ix] + xs[ix + 1]) / 2, (ys[iy] + ys[iy + 1]) / 2});
            } else {
                centers.put(id, new double[]{xs[ix], ys[iy]});
            }
        }
        for (String p : pins) {
            double sx = 0, sy = 0;
            int c = 0;
            for (Edge e : edges) {
                String other = e.from().equals(p) ? e.to() : e.to().equals(p) ? e.from() : null;
                if (other != null && centers.containsKey(other)) {
                    sx += centers.get(other)[0];
                    sy += centers.get(other)[1];
                    c++;
                }
            }
            centers.put(p, c == 0 ? new double[]{0, 0} : new double[]{sx / c, sy / c});
        }

        // ---- how long did each road actually come out (visible length, in meters)? ----
        List<Double> measured = new ArrayList<>();
        for (Edge e : edges) {
            boolean horizontal = e.dir() == 'E' || e.dir() == 'W';
            boolean vertical = e.dir() == 'N' || e.dir() == 'S';
            if (!(horizontal || vertical) || !centers.containsKey(e.from()) || !centers.containsKey(e.to())) {
                measured.add(0.0);
                continue;
            }
            double sign = (e.dir() == 'E' || e.dir() == 'S') ? 1 : -1;
            double fromWall = wallPos(centers, rects, e.from(), horizontal, sign > 0);
            double toWall = wallPos(centers, rects, e.to(), horizontal, sign < 0);
            measured.add(Math.max(0, sign * (toWall - fromWall)) / pxPerMeter);
        }
        return new Result(centers, rects, measured);
    }

    /** Variable index of the wall of a node on one axis: the far wall (hi) or near wall (lo); a dot has just one. */
    private static int wall(Map<String, Integer> var, Map<String, double[]> sizes, String id, boolean hi) {
        return var.get(id) + (sizes.containsKey(id) && hi ? 1 : 0);
    }

    private static double wallPos(Map<String, double[]> centers, Map<String, double[]> rects, String id,
                                  boolean horizontal, boolean hi) {
        double[] r = rects.get(id);
        if (r == null) {
            return centers.get(id)[horizontal ? 0 : 1];
        }
        return horizontal ? (hi ? r[2] : r[0]) : (hi ? r[3] : r[1]);
    }

    /** center(b) - center(a) = 0, where a center is a dot's position or the middle of a building's two walls. */
    private static void centerEq(double[][] m, double[] rhs, Map<String, Integer> var, Map<String, double[]> sizes,
                                 String a, String b, double w) {
        List<Integer> idx = new ArrayList<>();
        List<Double> coef = new ArrayList<>();
        collectCenter(idx, coef, var, sizes, b, 1);
        collectCenter(idx, coef, var, sizes, a, -1);
        int[] i = new int[idx.size()];
        double[] c = new double[idx.size()];
        for (int k = 0; k < i.length; k++) {
            i[k] = idx.get(k);
            c[k] = coef.get(k);
        }
        eq(m, rhs, i, c, 0, w);
    }

    private static void collectCenter(List<Integer> idx, List<Double> coef, Map<String, Integer> var,
                                      Map<String, double[]> sizes, String id, double sign) {
        int v = var.get(id);
        if (sizes.containsKey(id)) {
            idx.add(v);
            coef.add(sign * 0.5);
            idx.add(v + 1);
            coef.add(sign * 0.5);
        } else {
            idx.add(v);
            coef.add(sign);
        }
    }

    /** Adds the equation  sum(coef[k] * v[idx[k]]) = target  with weight w to the normal equations. */
    private static void eq(double[][] m, double[] rhs, int[] idx, double[] coef, double target, double w) {
        for (int a = 0; a < idx.length; a++) {
            for (int b = 0; b < idx.length; b++) {
                m[idx[a]][idx[b]] += w * coef[a] * coef[b];
            }
            rhs[idx[a]] += w * coef[a] * target;
        }
    }

    /** Solves A x = b (Gaussian elimination with partial pivoting). */
    private static double[] gauss(double[][] a, double[] b) {
        int n = b.length;
        double[][] m = new double[n][n + 1];
        for (int i = 0; i < n; i++) {
            System.arraycopy(a[i], 0, m[i], 0, n);
            m[i][n] = b[i];
        }
        for (int col = 0; col < n; col++) {
            int piv = col;
            for (int r = col + 1; r < n; r++) {
                if (Math.abs(m[r][col]) > Math.abs(m[piv][col])) {
                    piv = r;
                }
            }
            double[] t = m[col]; m[col] = m[piv]; m[piv] = t;
            double d = m[col][col];
            if (Math.abs(d) < 1e-12) {
                continue;
            }
            for (int r = col + 1; r < n; r++) {
                double f = m[r][col] / d;
                for (int c = col; c <= n; c++) {
                    m[r][c] -= f * m[col][c];
                }
            }
        }
        double[] x = new double[n];
        for (int i = n - 1; i >= 0; i--) {
            double s = m[i][n];
            for (int c = i + 1; c < n; c++) {
                s -= m[i][c] * x[c];
            }
            x[i] = Math.abs(m[i][i]) < 1e-12 ? 0 : s / m[i][i];
        }
        return x;
    }
}