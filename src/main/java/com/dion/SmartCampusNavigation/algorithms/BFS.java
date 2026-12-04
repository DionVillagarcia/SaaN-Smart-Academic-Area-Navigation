package com.dion.SmartCampusNavigation.algorithms;

import com.dion.SmartCampusNavigation.graph.Graph;
import com.dion.SmartCampusNavigation.model.Edge;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.*;


public class BFS {

    // CSV data
    private static final Map<String, String> buildingNameToId =
            new HashMap<>();

    private static final Map<String, String> roomToBuilding =
            new HashMap<>();

    private static final Map<String, String> nodeNameToId =
            new HashMap<>();

    private static final Map<String, String> idToName =
            new HashMap<>();

    // Navigation graph
    private static final Map<String, List<String>> graph =
            new HashMap<>();

    // Node information
    private static final Map<String, Boolean> passThrough =
            new HashMap<>();

    private static final Set<String> buildings =
            new HashSet<>();

    public static void main(String[] args) {

        try {

            System.out.println(System.getProperty("user.dir"));

            loadBuildings();
            loadNodes();
            loadLocations();
            loadPathways();

            Scanner scanner = new Scanner(System.in);

            System.out.println("\n===== SMART CAMPUS NAVIGATION =====");

            System.out.print("Enter Current Building/Location: ");
            String currentInput =
                    scanner.nextLine().trim().toUpperCase();

            System.out.print("Enter Destination Building/Location: ");
            String destinationInput =
                    scanner.nextLine().trim().toUpperCase();

            String start = getDestinationBuilding(currentInput);

            String destination =
                    getDestinationBuilding(destinationInput);

            if (start == null) {
                System.out.println("Current location not found.");
                return;
            }

            if (destination == null) {
                System.out.println("Destination location not found.");
                return;
            }

            // Find shortest route using BFS
            List<String> path =
                    findShortestPath(start, destination);

            if (path.isEmpty()) {
                System.out.println("No route found.");
                return;
            }

            System.out.println("\nCurrent Location: " +
                    getDisplayName(start));

            System.out.println("Destination: " +
                    getDisplayName(destination));

            System.out.println("\n===== SHORTEST ROUTE =====");

            for (int i = 0; i < path.size(); i++) {

                System.out.print(getDisplayName(path.get(i)));

                if (i < path.size() - 1) {
                    System.out.print(" -> ");
                }
            }

            System.out.println();

            System.out.println("\nTotal Nodes Traversed: " +
                    (path.size() - 1));

        } catch (Exception e) {
            e.printStackTrace();
        }
    }


    // Reads CSV files from resources/data
    private static BufferedReader getReader(String fileName)
            throws IOException {

        String path = "../resources/data/" + fileName;

        return new BufferedReader(new FileReader(path));
    }


    // Loads building.csv
    private static void loadBuildings() throws IOException {

        try (BufferedReader br = getReader("building.csv")) {

            br.readLine(); // Skip header

            String line;

            while ((line = br.readLine()) != null) {

                String[] parts = line.split(",", -1);

                if (parts.length < 2) {
                    continue;
                }

                String buildingId =
                        parts[0].trim().toUpperCase();

                String buildingName =
                        parts[1].trim().toUpperCase();

                buildings.add(buildingId);

                buildingNameToId.put(
                        buildingName,
                        buildingId
                );

                idToName.put(buildingId, buildingName);
            }
        }
    }


    // Loads nodes.csv
    private static void loadNodes() throws IOException {

        try (BufferedReader br = getReader("nodes.csv")) {

            br.readLine(); // Skip header

            String line;

            while ((line = br.readLine()) != null) {

                String[] parts = line.split(",", -1);

                if (parts.length < 3) {
                    continue;
                }

                String nodeId =
                        parts[0].trim().toUpperCase();

                String nodeName =
                        parts[1].trim().toUpperCase();

                boolean isPassThrough =
                        Boolean.parseBoolean(parts[2].trim());

                nodeNameToId.put(nodeName, nodeId);

                idToName.put(nodeId, nodeName);

                passThrough.put(nodeId, isPassThrough);

                // Make sure every node exists in the graph
                graph.putIfAbsent(nodeId, new ArrayList<>());
            }
        }
    }


    // Loads locations.csv
    private static void loadLocations() throws IOException {

        try (BufferedReader br = getReader("locations.csv")) {

            br.readLine(); // Skip header

            String line;

            while ((line = br.readLine()) != null) {

                String[] parts = line.split(",", -1);

                if (parts.length < 5) {
                    continue;
                }

                String locationId =
                        parts[0].trim().toUpperCase();

                String buildingId =
                        parts[1].trim().toUpperCase();

                String floor =
                        parts[2].trim().toUpperCase();

                String room =
                        parts[3].trim().toUpperCase();

                String locationName =
                        parts[4].trim().toUpperCase();

                // Map full location ID to building
                roomToBuilding.put(locationId, buildingId);

                // Map room code to building
                if (!room.isEmpty()) {
                    roomToBuilding.put(room, buildingId);
                }

                // Map location name when unique
                // Avoid ambiguous names such as Classroom
            }
        }
    }


    // Loads pathways.csv
   
    private static void loadPathways() throws IOException {

        try (BufferedReader br = getReader("pathways.csv")) {

            br.readLine(); // Skip header

            String line;

            while ((line = br.readLine()) != null) {

                String[] parts = line.split(",", -1);

                if (parts.length < 4) {
                    continue;
                }

                String from = parts[0].trim().toUpperCase();
                String to = parts[1].trim().toUpperCase();

                // Add forward connection
                graph.computeIfAbsent(
                        from,
                        k -> new ArrayList<>()
                ).add(to);

                // Add reverse connection
                graph.computeIfAbsent(
                        to,
                        k -> new ArrayList<>()
                ).add(from);
            }
        }
    }


    // Converts building names, room codes, and node names into IDs
    private static String getDestinationBuilding(String input) {

        input = input.trim().toUpperCase();

        // Check building ID
        if (buildings.contains(input)) {
            return input;
        }

        // Check building name
        if (buildingNameToId.containsKey(input)) {
            return buildingNameToId.get(input);
        }

        // Check navigation node ID
        if (graph.containsKey(input)) {
            return input;
        }

        // Check navigation node name
        if (nodeNameToId.containsKey(input)) {
            return nodeNameToId.get(input);
        }

        // Check room ID or room code
        if (roomToBuilding.containsKey(input)) {
            return roomToBuilding.get(input);
        }

        return null;
    }


    // Gets readable names for route output
    private static String getDisplayName(String id) {

        return idToName.getOrDefault(id, id);
    }


    // BFS shortest path algorithm
    public static List<String> findShortestPath(
            String start,
            String destination) {

        Queue<String> queue = new LinkedList<>();

        Set<String> visited = new HashSet<>();

        Map<String, String> parent = new HashMap<>();

        queue.offer(start);

        visited.add(start);

        // Main BFS loop
        while (!queue.isEmpty()) {

            String current = queue.poll();

            // Stop when destination is found
            if (current.equals(destination)) {
                break;
            }

            // Explore neighboring nodes
            for (String neighbor :
                    graph.getOrDefault(
                            current,
                            Collections.emptyList())) {

                if (!visited.contains(neighbor)) {

                    visited.add(neighbor);

                    parent.put(neighbor, current);

                    queue.offer(neighbor);
                }
            }
        }

        // Destination cannot be reached
        if (!visited.contains(destination)) {
            return Collections.emptyList();
        }

        // Reconstruct shortest path
        List<String> path = new ArrayList<>();

        String current = destination;

        while (current != null) {

            path.add(current);

            current = parent.get(current);
        }

        Collections.reverse(path);

        return path;
    }

    /** Runs BFS over the campus graph, respecting node pass-through rules. */
    public static List<String> findShortestPath(
            Graph campusGraph,
            String start,
            String destination) {
        if (campusGraph == null || start == null || destination == null
                || !campusGraph.containsNode(start)
                || !campusGraph.containsNode(destination)) {
            return Collections.emptyList();
        }
        if (start.equals(destination)) {
            return List.of(start);
        }

        Queue<String> queue = new LinkedList<>();
        Set<String> visited = new HashSet<>();
        Map<String, String> parent = new HashMap<>();

        queue.offer(start);
        visited.add(start);

        while (!queue.isEmpty()) {
            String current = queue.poll();
            if (current.equals(destination)) {
                break;
            }
            if (!current.equals(start) && !campusGraph.canPassThrough(current)) {
                continue;
            }
            for (Edge edge : campusGraph.outgoingEdges(current)) {
                String neighbor = edge.toNodeId();
                if (!visited.contains(neighbor)) {
                    visited.add(neighbor);
                    parent.put(neighbor, current);
                    queue.offer(neighbor);
                }
            }
        }

        if (!visited.contains(destination)) {
            return Collections.emptyList();
        }

        List<String> path = new ArrayList<>();
        String current = destination;
        while (current != null) {
            path.add(current);
            current = parent.get(current);
        }
        Collections.reverse(path);
        return path;
    }
}
