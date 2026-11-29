package com.dion.SmartCampusNavigation;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Loads the HARD-CODED map from CSV files in src/main/resources/data/. Columns are found by header
 * name, so column order does not matter and extra columns (road_type, direction...) are ignored.
 *
 *   nodes.csv      node_id, node_name, pass_through, x, y   (x,y only for the dots: gate, P*, R*, J*, B*;
 *                                                            blank for buildings)
 *   building.csv   building_id, building_name, x, y, width, height [, node_x, node_y]
 *   pathways.csv  from, to, distance_m              (blank distance_m = pixel distance / PX_PER_METER)
 *
 * (locations.csv is NOT read here: that one is the rooms list.)
 *
 * What is drawn comes from x/y/width/height. What the router uses comes from distance_m, so the two
 * are independent: moving a building on screen never changes a route's length.
 */
public final class MapLoader {

    /** Only used to fill in a blank distance_m. */
    private static final double PX_PER_METER = 9;

    public final List<MapNode> nodes = new ArrayList<>();
    public final List<Road> roads = new ArrayList<>();
    public final List<Building> buildings = new ArrayList<>();

    /** ids of the nodes that are buildings (rows of building.csv); every other node is a path node. */
    public final java.util.Set<String> buildingIds = new java.util.HashSet<>();

    public MapLoader() {
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, Boolean> passThrough = new HashMap<>();
        List<Map<String, String>> nodeRows = readCsv("/data/nodes.csv");
        for (Map<String, String> r : nodeRows) {
            String id = r.get("node_id");
            names.put(id, r.get("node_name"));
            String p = r.get("pass_through");
            passThrough.put(id, p == null || p.isEmpty() || Boolean.parseBoolean(p));
        }

        Map<String, MapNode> byId = new HashMap<>();

        // ---- buildings: rectangle + a node (center, or node_x/node_y if given) ----
        for (Map<String, String> r : readCsv("/data/building.csv")) {
            String id = r.get("building_id");
            double x = num(r.get("x"));
            double y = num(r.get("y"));
            double w = num(r.get("width"));
            double h = num(r.get("height"));

            String buildingName = r.get("building_name");
            buildingIds.add(id);
            buildings.add(new Building(buildingName, List.of(
                    new double[]{x, y},
                    new double[]{x + w, y},
                    new double[]{x + w, y + h},
                    new double[]{x, y + h})));

            double nx = x + w / 2;
            double ny = y + h / 2;
            String sx = r.get("node_x");
            String sy = r.get("node_y");
            if (sx != null && !sx.isEmpty() && sy != null && !sy.isEmpty()) {
                nx = num(sx);
                ny = num(sy);
            }
            addNode(byId, names, passThrough, id, buildingName, nx, ny);
        }

        // ---- junctions and the gate: the rows of nodes.csv that have x and y ----
        for (Map<String, String> r : nodeRows) {
            String id = r.get("node_id");
            String x = r.get("x");
            String y = r.get("y");
            if (byId.containsKey(id) || x == null || x.isEmpty() || y == null || y.isEmpty()) {
                continue;   // buildings are placed from building.csv
            }
            addNode(byId, names, passThrough, id, id, num(x), num(y));
        }

        for (String id : names.keySet()) {
            if (!byId.containsKey(id)) {
                System.err.println("nodes.csv: '" + id + "' has no position (no row in building.csv and no x,y in nodes.csv)");
            }
        }

        // ---- roads ----
        for (Map<String, String> r : readCsv("/data/pathways.csv")) {
            MapNode a = byId.get(r.get("from"));
            MapNode b = byId.get(r.get("to"));
            if (a == null || b == null) {
                System.err.println("pathways.csv: unknown id in row " + r.get("from") + " -> " + r.get("to"));
                continue;
            }
            String d = r.get("distance_m");
            double meters = (d == null || d.isEmpty())
                    ? Math.round(Math.hypot(b.x() - a.x(), b.y() - a.y()) / PX_PER_METER)
                    : num(d);
            roads.add(new Road(a, b, meters));
        }
    }

    private void addNode(Map<String, MapNode> byId, Map<String, String> names, Map<String, Boolean> passThrough,
                         String id, String fallbackName, double x, double y) {
        MapNode node = new MapNode(id, names.getOrDefault(id, fallbackName), x, y, passThrough.getOrDefault(id, true));
        nodes.add(node);
        byId.put(id, node);
    }

    // =====================================================================
    // CSV helpers
    // =====================================================================

    /** Reads a CSV from the classpath into rows keyed by (lower-case) header name; cells are trimmed. */
    private static List<Map<String, String>> readCsv(String resource) {
        List<Map<String, String>> rows = new ArrayList<>();
        try (InputStream in = MapLoader.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Missing resource: " + resource
                        + " (it must be under src/main/resources)");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            String[] header = null;
            while ((line = reader.readLine()) != null) {
                line = line.replace("﻿", "").trim();
                if (line.isEmpty()) {
                    continue;
                }
                String[] cells = line.split(",", -1);
                for (int i = 0; i < cells.length; i++) {
                    cells[i] = cells[i].trim();
                }
                if (header == null) {
                    header = cells;
                    for (int i = 0; i < header.length; i++) {
                        header[i] = header[i].toLowerCase(Locale.ROOT);
                    }
                    continue;
                }
                Map<String, String> row = new HashMap<>();
                for (int i = 0; i < header.length && i < cells.length; i++) {
                    row.put(header[i], cells[i]);
                }
                rows.add(row);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return rows;
    }

    private static double num(String s) {
        return Double.parseDouble(s);
    }
}