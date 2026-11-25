package com.dion.SmartCampusNavigation;

import java.util.ArrayList;
import java.util.List;

/**
 * Hard-coded fake map so the UI can be built and tested before the backend/data files exist.
 * Replace the contents of these lists with real loaded data later; MapCanvas won't care.
 */
public final class SampleData {

    public final List<MapNode> nodes = new ArrayList<>();
    public final List<Road> roads = new ArrayList<>();
    public final List<Building> buildings = new ArrayList<>();

    public SampleData() {
        MapNode a = node("A", "Main Gate", 60, 60);
        MapNode b = node("B", "Library", 260, 60);
        MapNode c = node("C", "Cafeteria", 480, 60);
        MapNode d = node("D", "Gym", 740, 60);
        MapNode e = node("E", "Dormitory", 60, 250);
        MapNode f = node("F", "Plaza", 330, 250);
        MapNode g = node("G", "Science Lab", 600, 250);
        MapNode h = node("H", "Admin Office", 740, 250);
        MapNode i = node("I", "Parking", 200, 430);
        MapNode j = node("J", "Field", 500, 430);

        road(a, b); road(b, c); road(c, d);
        road(a, e); road(b, f); road(c, g); road(d, h);
        road(e, f); road(f, g); road(g, h);
        road(e, i); road(f, i); road(f, j); road(g, j); road(i, j);

        rect("Library Hall", 120, 90, 100, 70);
        rect("Cafeteria Block", 300, 90, 140, 70);
        rect("Gym Hall", 520, 90, 170, 70);
        rect("Dorm A", 100, 280, 90, 100);
        rect("Lab Building", 390, 280, 170, 90);
        rect("Admin Building", 640, 280, 80, 110);
    }

    private MapNode node(String id, String name, double x, double y) {
        MapNode n = new MapNode(id, name, x, y);
        nodes.add(n);
        return n;
    }

    private void road(MapNode from, MapNode to) {
        double dist = Math.hypot(to.x() - from.x(), to.y() - from.y());
        roads.add(new Road(from, to, dist));
    }

    private void rect(String name, double x, double y, double w, double h) {
        buildings.add(new Building(name, List.of(
                new double[]{x, y}, new double[]{x + w, y},
                new double[]{x + w, y + h}, new double[]{x, y + h})));
    }
}