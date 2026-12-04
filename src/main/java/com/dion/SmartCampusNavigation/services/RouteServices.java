package com.dion.SmartCampusNavigation.services;

import com.dion.SmartCampusNavigation.algorithms.Dijkstra;
import com.dion.SmartCampusNavigation.algorithms.Greedy;
import com.dion.SmartCampusNavigation.data.CampusDataLoader;
import com.dion.SmartCampusNavigation.graph.Graph;
import com.dion.SmartCampusNavigation.model.Building;
import com.dion.SmartCampusNavigation.model.CampusNode;
import com.dion.SmartCampusNavigation.model.Edge;
import com.dion.SmartCampusNavigation.model.Location;
import com.dion.SmartCampusNavigation.model.LocationDirectoryEntry;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public final class RouteServices {
    private final CampusDataLoader dataLoader;

    public RouteServices(CampusDataLoader dataLoader) {
        this.dataLoader = dataLoader;
    }

    public boolean testConnection() throws SQLException {
        return dataLoader.testConnection();
    }

    public List<Building> listBuildings() throws SQLException {
        List<Building> buildings = new ArrayList<>();
        try (Connection connection = dataLoader.openConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(
                     "SELECT building_id, building_name FROM buildings ORDER BY building_name")) {
            while (resultSet.next()) {
                buildings.add(new Building(
                        resultSet.getString("building_id"),
                        resultSet.getString("building_name")));
            }
        }
        return List.copyOf(buildings);
    }

    public List<CampusNode> listNodes() throws SQLException {
        List<CampusNode> nodes = new ArrayList<>();
        try (Connection connection = dataLoader.openConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("""
                     SELECT node_id, node_name, pass_through
                     FROM nodes
                     ORDER BY node_name, node_id
                     """)) {
            while (resultSet.next()) {
                nodes.add(new CampusNode(
                        resultSet.getString("node_id"),
                        resultSet.getString("node_name"),
                        resultSet.getInt("pass_through") != 0));
            }
        }
        return List.copyOf(nodes);
    }

    public List<LocationDirectoryEntry> listLocations() throws SQLException {
        return queryLocations("");
    }

    public List<LocationDirectoryEntry> searchLocations(String searchText) throws SQLException {
        if (searchText == null || searchText.isBlank()) {
            return List.of();
        }
        return queryLocations(searchText.trim());
    }

    private List<LocationDirectoryEntry> queryLocations(String searchText) throws SQLException {
        List<LocationDirectoryEntry> results = new ArrayList<>();
        boolean filter = !searchText.isEmpty();
        String query = """
                SELECT l.location_id, l.building_id, l.floor, l.room, l.location_name,
                       b.building_name
                FROM locations l
                JOIN buildings b ON b.building_id = l.building_id
                """ + (filter ? """
                WHERE instr(lower(l.location_name), lower(?)) > 0
                   OR instr(lower(b.building_name), lower(?)) > 0
                   OR instr(lower(l.floor), lower(?)) > 0
                   OR instr(lower(l.room), lower(?)) > 0
                """ : "") + """
                ORDER BY l.location_name, b.building_name, l.floor, l.room
                """;
        try (Connection connection = dataLoader.openConnection();
             PreparedStatement statement = connection.prepareStatement(query)) {
            if (filter) {
                for (int parameter = 1; parameter <= 4; parameter++) {
                    statement.setString(parameter, searchText);
                }
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    Location location = new Location(
                            resultSet.getString("location_id"),
                            resultSet.getString("building_id"),
                            resultSet.getString("floor"),
                            resultSet.getString("room"),
                            resultSet.getString("location_name"));
                    results.add(new LocationDirectoryEntry(
                            location, resultSet.getString("building_name")));
                }
            }
        }
        return List.copyOf(results);
    }

    public List<String> missingDistanceEdges() throws SQLException {
        List<String> missingEdges = new ArrayList<>();
        try (Connection connection = dataLoader.openConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("""
                     SELECT COALESCE(source.node_name, pathways.from_node_id) AS source_name,
                            COALESCE(destination.node_name, pathways.to_node_id) AS destination_name
                     FROM pathways
                     LEFT JOIN nodes source ON source.node_id = pathways.from_node_id
                     LEFT JOIN nodes destination ON destination.node_id = pathways.to_node_id
                     WHERE pathways.distance_m IS NULL
                     ORDER BY pathways.from_node_id, pathways.to_node_id
                     """)) {
            while (resultSet.next()) {
                missingEdges.add(resultSet.getString("source_name")
                        + " - " + resultSet.getString("destination_name"));
            }
        }
        return List.copyOf(missingEdges);
    }

    public Dijkstra.Path findBuildingRoute(String startBuildingId, String destinationBuildingId)
            throws SQLException {
        return findBuildingRoute(startBuildingId, destinationBuildingId, Dijkstra.Mode.WALKING);
    }

    public Dijkstra.Path findBuildingRoute(
            String startBuildingId,
            String destinationBuildingId,
            Dijkstra.Mode mode) throws SQLException {
        return findRoute(startBuildingId, destinationBuildingId, mode);
    }

    public Graph loadGraph() throws SQLException {
        Graph graph = new Graph();
        try (Connection connection = dataLoader.openConnection()) {
            try (Statement statement = connection.createStatement();
                 ResultSet resultSet = statement.executeQuery("""
                         SELECT node_id, node_name, pass_through FROM nodes
                         """)) {
                while (resultSet.next()) {
                    graph.addNode(
                            resultSet.getString("node_id"),
                            resultSet.getString("node_name"),
                            resultSet.getInt("pass_through") != 0);
                }
            }
            try (Statement statement = connection.createStatement();
                 ResultSet resultSet = statement.executeQuery("""
                         SELECT from_node_id, to_node_id, distance_m, road_type
                         FROM pathways
                         ORDER BY from_node_id, to_node_id
                         """)) {
                while (resultSet.next()) {
                    double storedDistance = resultSet.getDouble("distance_m");
                    Double distance = resultSet.wasNull() ? null : storedDistance;
                    Edge edge = new Edge(
                            resultSet.getString("from_node_id"),
                            resultSet.getString("to_node_id"),
                            distance,
                            Edge.RoadType.fromCsv(resultSet.getString("road_type")));
                    graph.addDirectedEdge(edge);
                    graph.addDirectedEdge(new Edge(
                            edge.toNodeId(), edge.fromNodeId(), edge.distance(), edge.roadType()));
                }
            }
        }
        return graph;
    }

    public Dijkstra.Path findGraphRoute(String startNodeId, String destinationNodeId, Dijkstra.Mode mode)
            throws SQLException {
        Graph graph = loadGraph();
        return new Dijkstra().findShortestPath(graph, startNodeId, destinationNodeId, mode);
    }

    public Dijkstra.Path findRouteBetweenLocations(
            String startLocationId,
            String destinationLocationId)
            throws SQLException {
        return findRoute(startLocationId, destinationLocationId, Dijkstra.Mode.WALKING);
    }

    public Dijkstra.Path findRoute(String startId, String destinationId) throws SQLException {
        return findRoute(startId, destinationId, Dijkstra.Mode.WALKING);
    }

    public Dijkstra.Path findRoute(String startId, String destinationId, Dijkstra.Mode mode)
            throws SQLException {
        return findGraphRoute(resolveBuildingId(startId), resolveBuildingId(destinationId), mode);
    }

    /**
     * Finds the fastest path between two nodes using the greedy algorithm.
     * The result is identical regardless of walking or vehicle mode because
     * the greedy algorithm uses raw real-world edge distances with no
     * mode-based multipliers.
     */
    public Greedy.Path findFastRoute(String startNodeId, String destinationNodeId)
            throws SQLException {
        Graph graph = loadGraph();
        return Greedy.findFastestPath(graph, startNodeId, destinationNodeId);
    }

    private String resolveBuildingId(String buildingOrLocationId) throws SQLException {
        try (Connection connection = dataLoader.openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT building_id FROM buildings WHERE building_id = ?
                     UNION ALL
                     SELECT building_id FROM locations WHERE location_id = ?
                     LIMIT 1
                     """)) {
            statement.setString(1, buildingOrLocationId);
            statement.setString(2, buildingOrLocationId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new IllegalArgumentException(
                            "Unknown building or location ID: " + buildingOrLocationId);
                }
                return resultSet.getString("building_id");
            }
        }
    }

}
