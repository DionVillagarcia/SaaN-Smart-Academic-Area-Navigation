package com.dion.SmartCampusNavigation.graph;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.dion.SmartCampusNavigation.model.Building;
import com.dion.SmartCampusNavigation.model.Edge;

/** Campus building network: HashMaps for building lookup and adjacency lists. */
public class Graph {
    private final Map<String, Building> buildings = new HashMap<>();
    private final Map<String, List<Edge>> adjacency = new HashMap<>();

    public void addBuilding(Building building) {
        buildings.put(building.getId(), building);
        adjacency.putIfAbsent(building.getId(), new ArrayList<>());
    }

    /** Adds a two-way pathway between two buildings. */
    public void addEdge(String idA, String idB, double distance) {
        if (!buildings.containsKey(idA) || !buildings.containsKey(idB)) {
            throw new IllegalArgumentException("Unknown building: " + idA + " or " + idB);
        }
        adjacency.get(idA).add(new Edge(idA, idB, distance));
        adjacency.get(idB).add(new Edge(idB, idA, distance));
    }

    public boolean containsBuilding(String id) { return buildings.containsKey(id); }

    public Building getBuilding(String id) { return buildings.get(id); }

    public List<Edge> getNeighbors(String id) { return adjacency.get(id); }

    public Set<String> getBuildingIds() { return buildings.keySet(); }

    public int size() { return buildings.size(); }

    public void print() {
        for (String id : adjacency.keySet()) {
            System.out.println(buildings.get(id) + " -> " + adjacency.get(id));
        }
    }
}