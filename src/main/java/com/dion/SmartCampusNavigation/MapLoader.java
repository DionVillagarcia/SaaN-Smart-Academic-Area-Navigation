package com.dion.SmartCampusNavigation;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads the map from three CSV files in src/main/resources/data/:
 *
 *   building.csv   building_id, building_name, x, y, width, height
 *   locations.csv  locations_id, x, y
 *   pathways.csv   from_id, to_id        (ids can be building ids or junction ids)
 *
 * It exposes the same three lists as SampleData (nodes, roads, buildings), so it is a
 * drop-in replacement:   new SampleData()  ->  new MapLoader()
 *
 * How the data becomes graph + drawing:
 *   - every building becomes a drawn rectangle AND a graph node at its center (id = building_id)
 *   - every junction becomes a graph node with no name (road corners / branch points)
 *   - every pathway row becomes a road; its distance is computed from the node coordinates
 */
public final class MapLoader {

    public final List<MapNode> nodes = new ArrayList<>();
    public final List<Road> roads = new ArrayList<>();
    public final List<Building> buildings = new ArrayList<>();

    public MapLoader() {
        Map<String, MapNode> byId = new HashMap<>();

        // ---- buildings: rectangle to draw + a node at its center ----
        for (String[] r : readCsv("/data/building.csv")) {
            String id = r[0];
            String name = r[1];
            double x = num(r[2]);
            double y = num(r[3]);
            double w = num(r[4]);
            double h = num(r[5]);

            buildings.add(new Building(name, List.of(
                    new double[]{x, y},
                    new double[]{x + w, y},
                    new double[]{x + w, y + h},
                    new double[]{x, y + h})));

            MapNode node = new MapNode(id, name, x + w / 2, y + h / 2);
            nodes.add(node);
            byId.put(id, node);
        }

        // ---- junctions: nodes on the roads that are not buildings ----
        for (String[] r : readCsv("/data/locations.csv")) {
            MapNode node = new MapNode(r[0], "", num(r[1]), num(r[2]));
            nodes.add(node);
            byId.put(r[0], node);
        }

        // ---- pathways: edges between any two nodes ----
        for (String[] r : readCsv("/data/pathways.csv")) {
            MapNode a = byId.get(r[0]);
            MapNode b = byId.get(r[1]);
            if (a == null || b == null) {
                System.err.println("pathways.csv: unknown id in row -> " + String.join(",", r));
                continue;
            }
            double distance = Math.hypot(b.x() - a.x(), b.y() - a.y());
            roads.add(new Road(a, b, distance));
        }
    }

    // =====================================================================
    // CSV helpers
    // =====================================================================

    /** Reads a CSV from the classpath, skips the header row and blank lines, trims every cell. */
    private static List<String[]> readCsv(String resource) {
        List<String[]> rows = new ArrayList<>();
        try (InputStream in = MapLoader.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Missing resource: " + resource
                        + " (it must be under src/main/resources)");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            boolean header = true;
            while ((line = reader.readLine()) != null) {
                line = line.replace("\uFEFF", "").trim();   // strip the invisible BOM Excel adds
                if (line.isEmpty()) {
                    continue;
                }
                if (header) {
                    header = false;
                    continue;
                }
                String[] cells = line.split(",", -1);
                for (int i = 0; i < cells.length; i++) {
                    cells[i] = cells[i].trim();
                }
                rows.add(cells);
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