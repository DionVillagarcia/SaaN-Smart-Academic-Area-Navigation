package com.dion.SmartCampusNavigation.controller;

import com.dion.SmartCampusNavigation.algorithms.BFS;
import com.dion.SmartCampusNavigation.algorithms.DFS;
import com.dion.SmartCampusNavigation.algorithms.Dijkstra;
import com.dion.SmartCampusNavigation.algorithms.PrimMST;
import com.dion.SmartCampusNavigation.data.CampusDataLoader;
import com.dion.SmartCampusNavigation.graph.Graph;
import com.dion.SmartCampusNavigation.model.Edge;
import com.dion.SmartCampusNavigation.services.RouteSelectionState;
import com.dion.SmartCampusNavigation.services.RouteServices;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Displays plain-text route computation results from Dijkstra, BFS, DFS, and
 * PrimMST side by side for the route selected on the Dashboard.
 */
public class AlgorithmController {
    @FXML private Label routeSummaryLabel;
    @FXML private TextArea dijkstraOutput;
    @FXML private TextArea bfsOutput;
    @FXML private TextArea dfsOutput;
    @FXML private TextArea primOutput;

    @FXML
    private void initialize() {
        if (!RouteSelectionState.hasCompleteSelection()) {
            routeSummaryLabel.setText(
                    "No route selected yet. Open Dashboard and choose a Current Location and Destination.");
            String placeholder = "No route selected.\n\nGo to Dashboard, select a Current Location and Destination, then open Algorithm again.";
            dijkstraOutput.setText(placeholder);
            bfsOutput.setText(placeholder);
            dfsOutput.setText(placeholder);
            primOutput.setText(placeholder);
            return;
        }

        String startId = RouteSelectionState.getStartNodeId();
        String destId = RouteSelectionState.getDestinationNodeId();
        String startName = RouteSelectionState.getStartNodeName();
        String destName = RouteSelectionState.getDestinationNodeName();
        Dijkstra.Mode mode = RouteSelectionState.getMode();
        String modeLabel = mode == Dijkstra.Mode.VEHICLE ? "Vehicle" : "Walking";

        CampusDataLoader dataLoader = new CampusDataLoader();
        RouteServices routeServices = new RouteServices(dataLoader);
        try {
            dataLoader.initializeAndLoad();
            Graph graph = routeServices.loadGraph();
            String resolvedStart = formatNode(graph, startId, startName);
            String resolvedDest = formatNode(graph, destId, destName);
            routeSummaryLabel.setText(
                    "Current Location: " + resolvedStart
                            + "   |   Destination: " + resolvedDest
                            + "   |   Mode: " + modeLabel);

            dijkstraOutput.setText(formatDijkstra(graph, startId, destId, mode));
            bfsOutput.setText(formatBfs(graph, startId, destId));
            dfsOutput.setText(formatDfs(graph, startId, destId));
            primOutput.setText(formatPrimMst(graph, startId, destId));
        } catch (SQLException | IOException | RuntimeException exception) {
            String error = "Unable to compute algorithms: " + exception.getMessage();
            routeSummaryLabel.setText(error);
            dijkstraOutput.setText(error);
            bfsOutput.setText(error);
            dfsOutput.setText(error);
            primOutput.setText(error);
        }
    }

    private static String formatDijkstra(Graph graph, String startId, String destId, Dijkstra.Mode mode) {
        String modeLabel = mode == Dijkstra.Mode.VEHICLE ? "Vehicle" : "Walking";
        StringBuilder out = new StringBuilder();
        out.append("===== DIJKSTRA'S ALGORITHM =====\n");
        out.append("Current Location: ").append(formatNode(graph, startId, null)).append('\n');
        out.append("Destination: ").append(formatNode(graph, destId, null)).append('\n');
        out.append("Mode: ").append(modeLabel).append("\n\n");

        Dijkstra.Path route = new Dijkstra().findShortestPath(
                graph, startId, destId, mode);
        if (!route.isReachable()) {
            out.append("No route found.");
            return out.toString();
        }

        out.append("Shortest Route:\n");
        out.append(formatPathChain(graph, route.nodeIds())).append("\n\n");
        appendStepBreakdown(out, graph, route.nodeIds());
        out.append("\nTotal Nodes Traversed: ").append(Math.max(0, route.nodeIds().size() - 1)).append('\n');
        out.append(String.format(Locale.ROOT, "Total Distance: %.1f m%n", route.realDistanceMeters()));
        out.append(String.format(Locale.ROOT, "Weighted Cost: %.1f", route.weightedCost()));
        return out.toString();
    }

    private static String formatBfs(Graph graph, String startId, String destId) {
        StringBuilder out = new StringBuilder();
        out.append("===== BREADTH-FIRST SEARCH (BFS) =====\n");
        out.append("Current Location: ").append(formatNode(graph, startId, null)).append('\n');
        out.append("Destination: ").append(formatNode(graph, destId, null)).append("\n\n");

        List<String> path = BFS.findShortestPath(graph, startId, destId);
        if (path.isEmpty()) {
            out.append("No route found.");
            return out.toString();
        }

        out.append("Shortest Route (Fewest Hops):\n");
        out.append(formatPathChain(graph, path)).append("\n\n");
        double totalMeters = appendStepBreakdown(out, graph, path);
        out.append("\nTotal Nodes Traversed: ").append(Math.max(0, path.size() - 1)).append('\n');
        out.append(String.format(Locale.ROOT, "Total Known Distance: %.1f m", totalMeters));
        return out.toString();
    }

    private static String formatDfs(Graph graph, String startId, String destId) {
        StringBuilder out = new StringBuilder();
        out.append("===== DEPTH-FIRST SEARCH (DFS) =====\n");
        out.append("Current Location: ").append(formatNode(graph, startId, null)).append('\n');
        out.append("Destination: ").append(formatNode(graph, destId, null)).append("\n\n");

        List<String> path = DFS.findPath(graph, startId, destId);
        if (path.isEmpty()) {
            out.append("No route found.");
            return out.toString();
        }

        out.append("Route Found:\n");
        out.append(formatPathChain(graph, path)).append("\n\n");
        double totalMeters = appendStepBreakdown(out, graph, path);
        out.append("\nTotal Nodes Traversed: ").append(Math.max(0, path.size() - 1)).append('\n');
        out.append(String.format(Locale.ROOT, "Total Known Distance: %.1f m", totalMeters));
        return out.toString();
    }

    private static String formatPrimMst(Graph graph, String startId, String destId) {
        StringBuilder out = new StringBuilder();
        out.append("===== PRIM'S MST NAVIGATION =====\n");
        out.append("Current Location: ").append(formatNode(graph, startId, null)).append('\n');
        out.append("Destination: ").append(formatNode(graph, destId, null)).append("\n\n");

        try {
            PrimMST.RouteResult result = PrimMST.findRoute(graph, startId, destId);
            if (result.path().isEmpty()) {
                out.append("You are already at your destination!\n");
                out.append("Total Route Distance: 0.0 m\n");
                out.append(String.format(
                        Locale.ROOT,
                        "Total MST Network Distance: %.1f m",
                        result.mst().totalWeight));
                return out.toString();
            }

            out.append("MST Route:\n");
            out.append(formatNode(graph, startId, null));
            for (PrimMST.Edge edge : result.path()) {
                out.append(" -> ").append(formatNode(graph, edge.to, null));
            }
            out.append("\n\nMST Path / Selected Edges:\n");
            int step = 1;
            for (PrimMST.Edge edge : result.path()) {
                out.append("Step ").append(step++).append(": ")
                        .append(formatNode(graph, edge.from, null))
                        .append(" -> ")
                        .append(formatNode(graph, edge.to, null))
                        .append(String.format(Locale.ROOT, " (%.1f m)%n", edge.weight));
            }
            out.append("\nTotal Edges Traveled: ").append(result.path().size()).append('\n');
            out.append(String.format(Locale.ROOT, "Total Route Distance: %.1f m%n", result.routeDistance()));
            out.append(String.format(
                    Locale.ROOT,
                    "Total MST Network Distance: %.1f m",
                    result.mst().totalWeight));
            return out.toString();
        } catch (IllegalArgumentException | IllegalStateException exception) {
            out.append("Error: ").append(exception.getMessage());
            return out.toString();
        }
    }

    private static String formatPathChain(Graph graph, List<String> nodeIds) {
        return nodeIds.stream()
                .map(id -> formatNode(graph, id, null))
                .collect(Collectors.joining(" -> "));
    }

    private static double appendStepBreakdown(StringBuilder out, Graph graph, List<String> nodeIds) {
        if (nodeIds.size() <= 1) {
            out.append("Already at destination.\n");
            return 0.0;
        }
        out.append("Steps:\n");
        double totalMeters = 0.0;
        for (int i = 1; i < nodeIds.size(); i++) {
            String from = nodeIds.get(i - 1);
            String to = nodeIds.get(i);
            Edge edge = findEdge(graph, from, to);
            out.append("Step ").append(i).append(": ")
                    .append(formatNode(graph, from, null))
                    .append(" -> ")
                    .append(formatNode(graph, to, null));
            if (edge != null && edge.distance() != null) {
                totalMeters += edge.distance();
                out.append(String.format(Locale.ROOT, " (%.1f m)%n", edge.distance()));
            } else {
                out.append(" (distance N/A)\n");
            }
        }
        return totalMeters;
    }

    private static Edge findEdge(Graph graph, String from, String to) {
        Edge fallback = null;
        for (Edge edge : graph.outgoingEdges(from)) {
            if (edge.toNodeId().equals(to)) {
                if (edge.distance() != null) {
                    return edge;
                }
                fallback = edge;
            }
        }
        return fallback;
    }

    private static String formatNode(Graph graph, String nodeId, String fallbackName) {
        String name = graph.containsNode(nodeId) ? graph.nodeName(nodeId) : fallbackName;
        if (name == null || name.isBlank() || name.equalsIgnoreCase(nodeId)) {
            return nodeId;
        }
        return name + " (" + nodeId + ")";
    }
}
