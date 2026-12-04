package com.dion.SmartCampusNavigation.algorithms;

import com.dion.SmartCampusNavigation.graph.Graph;

import java.util.*;
import java.io.*;

public class PrimMST {

    // ==========================================
    // 1. EDGE CLASS
    // ==========================================

    public static class Edge {
        public String from;
        public String to;
        public double weight;

        public Edge(String from, String to, double weight) {
            if (!Double.isFinite(weight) || weight < 0) {
                throw new IllegalArgumentException(
                    "Invalid edge weight: " + weight
                );
            }

            this.from = from;
            this.to = to;
            this.weight = weight;
        }
    }

    // ==========================================
    // 2. MST RESULT CLASS
    // ==========================================

    public static class MSTResult {
        public List<Edge> edges;
        public double totalWeight;

        public MSTResult(List<Edge> edges, double totalWeight) {
            this.edges = edges;
            this.totalWeight = totalWeight;
        }
    }

    // ==========================================
    // 3. PRIM'S MINIMUM SPANNING TREE
    // ==========================================

    public static MSTResult findMST(
            Collection<String> nodes,
            Collection<Edge> edges,
            String startNode) {

        Set<String> uniqueNodes = new LinkedHashSet<>(nodes);

        Map<String, List<Edge>> graph = new HashMap<>();

        // Initialize adjacency list
        for (String node : uniqueNodes) {
            graph.put(node, new ArrayList<>());
        }

        // Build an undirected graph
        for (Edge edge : edges) {

            if (!graph.containsKey(edge.from)
                    || !graph.containsKey(edge.to)) {

                throw new IllegalArgumentException(
                    "Unknown node: " + edge.from + " - " + edge.to
                );
            }

            graph.get(edge.from).add(edge);

            graph.get(edge.to).add(
                new Edge(edge.to, edge.from, edge.weight)
            );
        }

        if (!graph.containsKey(startNode)) {
            throw new IllegalArgumentException(
                "Starting node does not exist: " + startNode
            );
        }

        // Priority queue selects the smallest edge
        PriorityQueue<Edge> pq = new PriorityQueue<>(
            Comparator.comparingDouble(e -> e.weight)
        );

        Set<String> visited = new HashSet<>();

        List<Edge> mstEdges = new ArrayList<>();

        double totalWeight = 0;

        // Begin at the selected node
        visited.add(startNode);

        pq.addAll(graph.get(startNode));

        // Construct the Minimum Spanning Tree
        while (!pq.isEmpty() && visited.size() < uniqueNodes.size()) {

            Edge current = pq.poll();

            // Skip already visited nodes
            if (visited.contains(current.to)) {
                continue;
            }

            visited.add(current.to);

            mstEdges.add(current);

            totalWeight += current.weight;

            // Add neighboring edges
            for (Edge next : graph.get(current.to)) {

                if (!visited.contains(next.to)) {
                    pq.offer(next);
                }
            }
        }

        // Check graph connectivity
        if (visited.size() != uniqueNodes.size()) {
            throw new IllegalStateException(
                "Graph is disconnected. MST cannot connect all nodes."
            );
        }

        return new MSTResult(mstEdges, totalWeight);
    }

    // ==========================================
    // 4. LOAD NODES FROM CSV
    // ==========================================

    public static Map<String, String> loadNodes(String filePath)
            throws IOException {

        Map<String, String> nodes = new LinkedHashMap<>();

        try (BufferedReader reader =
                new BufferedReader(new FileReader(filePath))) {

            String line;

            // Skip header
            reader.readLine();

            while ((line = reader.readLine()) != null) {

                String[] data = line.split(",", -1);

                if (data.length < 2) {
                    continue;
                }

                String nodeId = data[0].trim();
                String nodeName = data[1].trim();

                if (!nodeId.isEmpty()) {
                    nodes.put(nodeId, nodeName);
                }
            }
        }

        return nodes;
    }

    // ==========================================
    // 5. LOAD PATHWAYS FROM CSV
    // ==========================================

    public static List<Edge> loadEdges(
            String filePath,
            Set<String> validNodes) throws IOException {

        List<Edge> edges = new ArrayList<>();

        int skippedEdges = 0;

        try (BufferedReader reader =
                new BufferedReader(new FileReader(filePath))) {

            String line;

            // Skip header
            reader.readLine();

            while ((line = reader.readLine()) != null) {

                String[] data = line.split(",", -1);

                if (data.length < 3) {
                    skippedEdges++;
                    continue;
                }

                String from = data[0].trim();
                String to = data[1].trim();
                String distance = data[2].trim();

                // Skip missing distances
                if (distance.isEmpty()) {
                    skippedEdges++;
                    continue;
                }

                if (!validNodes.contains(from)
                        || !validNodes.contains(to)) {
                    throw new IOException(
                        "Pathway references an unknown node: "
                        + from + " - " + to
                    );
                }

                try {
                    double weight = Double.parseDouble(distance);

                    edges.add(new Edge(from, to, weight));

                } catch (NumberFormatException e) {
                    throw new IOException(
                        "Invalid distance: " + distance, e
                    );
                }
            }
        }

        System.out.println("Skipped invalid or missing edges: "
                + skippedEdges);

        return edges;
    }

    // ==========================================
    // 6. FIND LOCATION BY ID OR NAME
    // ==========================================

    public static String findLocation(
            String input,
            Map<String, String> nodes) {

        String search = input.trim();

        // Search using node ID
        for (String id : nodes.keySet()) {

            if (id.equalsIgnoreCase(search)) {
                return id;
            }
        }

        // Search using node name
        for (Map.Entry<String, String> entry : nodes.entrySet()) {

            if (entry.getValue().equalsIgnoreCase(search)) {
                return entry.getKey();
            }
        }

        return null;
    }

    // ==========================================
    // 7. FIND PATH INSIDE THE MST USING BFS
    // ==========================================

    public static List<Edge> findMSTPath(
            MSTResult mst,
            String start,
            String destination) {

        Map<String, List<Edge>> graph = new HashMap<>();

        // Build MST adjacency list
        for (Edge edge : mst.edges) {

            graph.computeIfAbsent(
                edge.from, k -> new ArrayList<>()
            ).add(edge);

            graph.computeIfAbsent(
                edge.to, k -> new ArrayList<>()
            ).add(
                new Edge(edge.to, edge.from, edge.weight)
            );
        }

        Queue<String> queue = new LinkedList<>();

        Set<String> visited = new HashSet<>();

        Map<String, String> parent = new HashMap<>();

        Map<String, Edge> parentEdge = new HashMap<>();

        queue.offer(start);

        visited.add(start);

        // BFS traversal
        while (!queue.isEmpty()) {

            String current = queue.poll();

            if (current.equals(destination)) {
                break;
            }

            for (Edge edge :
                    graph.getOrDefault(current, Collections.emptyList())) {

                if (!visited.contains(edge.to)) {

                    visited.add(edge.to);

                    parent.put(edge.to, current);

                    parentEdge.put(edge.to, edge);

                    queue.offer(edge.to);
                }
            }
        }

        // Check if destination was reached
        if (!visited.contains(destination)) {
            throw new IllegalStateException(
                "No path exists between the selected locations."
            );
        }

        // Reconstruct path
        List<Edge> path = new ArrayList<>();

        String current = destination;

        while (!current.equals(start)) {

            Edge edge = parentEdge.get(current);

            path.add(edge);

            current = parent.get(current);
        }

        Collections.reverse(path);

        return path;
    }

    // ==========================================
    // 8. DISPLAY LOCATION NAME
    // ==========================================

    public static String getDisplayName(
            String nodeId,
            Map<String, String> nodes) {

        return nodes.getOrDefault(nodeId, nodeId)
                + " (" + nodeId + ")";
    }

    // ==========================================
    // 9. MAIN METHOD
    // ==========================================

    public static void main(String[] args) {

        Scanner scanner = new Scanner(System.in);

        // CSV file locations
        String nodesFile = "src/main/resources/data/nodes.csv";

        String pathwaysFile = "src/main/resources/data/pathways.csv";

        try {

            System.out.println();
            System.out.println("========================================");
            System.out.println("     SMART CAMPUS NAVIGATION SYSTEM");
            System.out.println("       PRIM'S MST NAVIGATION");
            System.out.println("========================================");

            // Load campus databases
            Map<String, String> nodes = loadNodes(nodesFile);

            List<Edge> edges = loadEdges(
                pathwaysFile,
                nodes.keySet()
            );

            System.out.println();
            System.out.println("Campus nodes loaded: " + nodes.size());
            System.out.println("Campus pathways loaded: " + edges.size());

            // Ask for current location
            System.out.println();
            System.out.print("Enter your current location: ");

            String startInput = scanner.nextLine();

            String startNode = findLocation(startInput, nodes);

            if (startNode == null) {
                System.out.println("ERROR: Current location not found.");
                return;
            }

            // Ask for destination
            System.out.print("Enter your destination: ");

            String destinationInput = scanner.nextLine();

            String destinationNode = findLocation(
                destinationInput, nodes
            );

            if (destinationNode == null) {
                System.out.println("ERROR: Destination not found.");
                return;
            }

            if (startNode.equals(destinationNode)) {
                System.out.println();
                System.out.println("You are already at your destination!");
                System.out.println("Total Distance: 0 meters");
                return;
            }

            // Execute Prim's Algorithm
            MSTResult mst = findMST(
                nodes.keySet(),
                edges,
                startNode
            );

            // Find path inside the generated MST
            List<Edge> path = findMSTPath(
                mst,
                startNode,
                destinationNode
            );

            // Calculate route distance
            double routeDistance = 0;

            // Display navigation results
            System.out.println();
            System.out.println("========================================");
            System.out.println("           NAVIGATION RESULTS");
            System.out.println("========================================");

            System.out.println(
                "Current Location: "
                + getDisplayName(startNode, nodes)
            );

            System.out.println(
                "Destination: "
                + getDisplayName(destinationNode, nodes)
            );

            System.out.println();
            System.out.println("MST PATH / SELECTED EDGES");
            System.out.println("----------------------------------------");

            int step = 1;

            for (Edge edge : path) {

                System.out.println(
                    "Step " + step + ": "
                    + getDisplayName(edge.from, nodes)
                    + " -> "
                    + getDisplayName(edge.to, nodes)
                );

                System.out.println(
                    "         Distance: " + edge.weight + " meters"
                );

                routeDistance += edge.weight;

                step++;
            }

            System.out.println("----------------------------------------");

            System.out.println(
                "Total Edges Traveled: " + path.size()
            );

            System.out.println(
                "Total Route Distance: "
                + routeDistance + " meters"
            );

            System.out.println(
                "Total MST Network Distance: "
                + mst.totalWeight + " meters"
            );

            System.out.println("========================================");

            System.out.println(
                "Navigation calculated using Prim's MST."
            );

        } catch (IOException e) {

            System.out.println(
                "CSV ERROR: " + e.getMessage()
            );

            System.out.println(
                "Check your nodes.csv and pathways.csv file paths."
            );

        } catch (IllegalArgumentException |
                 IllegalStateException e) {

            System.out.println(
                "ERROR: " + e.getMessage()
            );

        } finally {
            scanner.close();
        }
    }

    public record RouteResult(MSTResult mst, List<Edge> path, double routeDistance) {
    }

    /** Builds an MST over weighted campus graph edges and extracts the path between endpoints. */
    public static RouteResult findRoute(
            Graph campusGraph,
            String startNode,
            String destinationNode) {
        if (campusGraph == null || startNode == null || destinationNode == null) {
            throw new IllegalArgumentException("Graph, start node, and destination node are required.");
        }
        List<Edge> uniqueEdges = new ArrayList<>();
        Set<String> seenPairs = new HashSet<>();
        for (String nodeId : campusGraph.nodeIds()) {
            for (com.dion.SmartCampusNavigation.model.Edge graphEdge : campusGraph.outgoingEdges(nodeId)) {
                if (graphEdge.distance() == null) {
                    continue;
                }
                String a = graphEdge.fromNodeId();
                String b = graphEdge.toNodeId();
                String pairKey = a.compareTo(b) <= 0 ? a + "\0" + b : b + "\0" + a;
                if (seenPairs.add(pairKey)) {
                    uniqueEdges.add(new Edge(a, b, graphEdge.distance()));
                }
            }
        }
        MSTResult mst = findMST(campusGraph.nodeIds(), uniqueEdges, startNode);
        if (startNode.equals(destinationNode)) {
            return new RouteResult(mst, List.of(), 0.0);
        }
        List<Edge> path = findMSTPath(mst, startNode, destinationNode);
        double routeDistance = 0.0;
        for (Edge edge : path) {
            routeDistance += edge.weight;
        }
        return new RouteResult(mst, path, routeDistance);
    }
}