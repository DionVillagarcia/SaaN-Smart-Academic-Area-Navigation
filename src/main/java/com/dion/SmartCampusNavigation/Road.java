package com.dion.SmartCampusNavigation;

import java.util.ArrayList;
import java.util.List;

/** A road between two nodes. distance is the edge weight used by Dijkstra. */
public record Road(MapNode from, MapNode to, double distance) {

    // =====================================================================
    // Drawing only: nothing below changes the graph, the weights or the routing.
    // =====================================================================

    /** The points this road is DRAWN through (see shapePoints). */
    public List<double[]> points(List<Building> buildings) {
        return shapePoints(from, to, buildings);
    }

    /**
     * World points from a to b. A road between a dot and a building runs straight (horizontal or
     * vertical) into the building's wall when the dot lines up with it, instead of slanting to the
     * building's center node. Anything else (building to building, a deliberately diagonal road)
     * stays a straight line. Used for the route highlight too, so MapCanvas calls it for a pair of
     * consecutive route nodes.
     */
    public static List<double[]> shapePoints(MapNode a, MapNode b, List<Building> buildings) {
        double[] ra = rectContaining(a, buildings);
        double[] rb = rectContaining(b, buildings);

        List<double[]> pts = new ArrayList<>();
        pts.add(new double[]{a.x(), a.y()});

        if (ra == null && rb != null) {                       // dot -> building
            double[] bend = bend(a, b, rb);
            if (bend != null) {
                pts.add(bend);
            }
        } else if (ra != null && rb == null) {                // building -> dot
            double[] bend = bend(b, a, ra);
            if (bend != null) {
                pts.add(bend);
            }
        }
        pts.add(new double[]{b.x(), b.y()});
        return pts;
    }

    /** The point where the road, coming straight from the dot, ends inside the building. */
    private static double[] bend(MapNode dot, MapNode bNode, double[] r) {
        if (dot.x() >= r[0] && dot.x() <= r[2]) {
            return new double[]{dot.x(), bNode.y()};          // straight up/down into the building
        }
        if (dot.y() >= r[1] && dot.y() <= r[3]) {
            return new double[]{bNode.x(), dot.y()};          // straight left/right into the building
        }
        return null;
    }

    /** {left, top, right, bottom} of the building this node sits in, or null for a plain dot. */
    private static double[] rectContaining(MapNode n, List<Building> buildings) {
        for (Building b : buildings) {
            double l = Double.MAX_VALUE, t = Double.MAX_VALUE, r = -Double.MAX_VALUE, d = -Double.MAX_VALUE;
            for (double[] c : b.corners()) {
                l = Math.min(l, c[0]);
                r = Math.max(r, c[0]);
                t = Math.min(t, c[1]);
                d = Math.max(d, c[1]);
            }
            if (n.x() >= l && n.x() <= r && n.y() >= t && n.y() <= d) {
                return new double[]{l, t, r, d};
            }
        }
        return null;
    }
}