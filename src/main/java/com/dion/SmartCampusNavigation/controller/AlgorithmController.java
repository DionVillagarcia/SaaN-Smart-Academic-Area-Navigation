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
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Displays route computation results from Dijkstra, BFS, DFS, and PrimMST in
 * four uniform, readable cards for the route selected on the Dashboard.
 */
public class AlgorithmController {
    @FXML private Label routeSummaryLabel;
    @FXML private VBox dijkstraBody;
    @FXML private VBox bfsBody;
    @FXML private VBox dfsBody;
    @FXML private VBox primBody;

    private record RouteStep(String fromName, String toName, Double distanceMeters) {
    }

    @FXML
    private void initialize() {
        if (!RouteSelectionState.hasCompleteSelection()) {
            routeSummaryLabel.setText(
                    "No route selected yet. Open Dashboard and choose a Current Location and Destination.");
            String placeholder = "Select a Current Location and Destination on the Dashboard to view this route.";
            renderMessage(dijkstraBody, placeholder);
            renderMessage(bfsBody, placeholder);
            renderMessage(dfsBody, placeholder);
            renderMessage(primBody, placeholder);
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
            String resolvedStart = displayName(graph, startId, startName);
            String resolvedDest = displayName(graph, destId, destName);
            routeSummaryLabel.setText(
                    resolvedStart + " \u2192 " + resolvedDest + "   \u2022   Mode: " + modeLabel);

            renderDijkstra(graph, startId, destId, mode);
            renderBfs(graph, startId, destId);
            renderDfs(graph, startId, destId);
            renderPrimMst(graph, startId, destId);
        } catch (SQLException | IOException | RuntimeException exception) {
            String error = "Unable to compute algorithms: " + exception.getMessage();
            routeSummaryLabel.setText(error);
            renderMessage(dijkstraBody, error);
            renderMessage(bfsBody, error);
            renderMessage(dfsBody, error);
            renderMessage(primBody, error);
        }
    }

    private void renderDijkstra(Graph graph, String startId, String destId, Dijkstra.Mode mode) {
        Dijkstra.Path route = new Dijkstra().findShortestPath(graph, startId, destId, mode);
        if (!route.isReachable()) {
            renderMessage(dijkstraBody, "No route found.");
            return;
        }
        List<RouteStep> steps = buildStepsFromNodes(graph, route.nodeIds());
        renderRouteCard(
                dijkstraBody,
                "Shortest Route",
                route.nodeIds(),
                steps,
                route.realDistanceMeters(),
                route.weightedCost(),
                graph);
    }

    private void renderBfs(Graph graph, String startId, String destId) {
        List<String> path = BFS.findShortestPath(graph, startId, destId);
        if (path.isEmpty()) {
            renderMessage(bfsBody, "No route found.");
            return;
        }
        List<RouteStep> steps = buildStepsFromNodes(graph, path);
        renderRouteCard(
                bfsBody,
                "Shortest Route",
                path,
                steps,
                sumStepDistances(steps),
                null,
                graph);
    }

    private void renderDfs(Graph graph, String startId, String destId) {
        List<String> path = DFS.findPath(graph, startId, destId);
        if (path.isEmpty()) {
            renderMessage(dfsBody, "No route found.");
            return;
        }
        List<RouteStep> steps = buildStepsFromNodes(graph, path);
        renderRouteCard(
                dfsBody,
                "Route",
                path,
                steps,
                sumStepDistances(steps),
                null,
                graph);
    }

    private void renderPrimMst(Graph graph, String startId, String destId) {
        try {
            PrimMST.RouteResult result = PrimMST.findRoute(graph, startId, destId);
            List<String> nodeIds = new ArrayList<>();
            nodeIds.add(startId);
            List<RouteStep> steps = new ArrayList<>();
            for (PrimMST.Edge edge : result.path()) {
                nodeIds.add(edge.to);
                steps.add(new RouteStep(
                        displayName(graph, edge.from, null),
                        displayName(graph, edge.to, null),
                        edge.weight));
            }
            renderRouteCard(
                    primBody,
                    "Route",
                    nodeIds,
                    steps,
                    result.routeDistance(),
                    null,
                    graph);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            renderMessage(primBody, "Unable to find route: " + exception.getMessage());
        }
    }

    private static void renderRouteCard(
            VBox body,
            String routeHeading,
            List<String> nodeIds,
            List<RouteStep> steps,
            double totalDistanceMeters,
            Double weightedCost,
            Graph graph) {
        body.getChildren().clear();

        Label routeTitle = new Label(routeHeading);
        routeTitle.getStyleClass().add("algo-section-label");

        String chainText = nodeIds.stream()
                .map(id -> displayName(graph, id, null))
                .collect(Collectors.joining(" \u2192 "));
        Label chainLabel = new Label(chainText);
        chainLabel.setWrapText(true);
        chainLabel.getStyleClass().add("algo-route-text");

        VBox routeBox = new VBox(4.0, routeTitle, chainLabel);
        routeBox.getStyleClass().add("algo-route-box");
        body.getChildren().add(routeBox);

        Label stepsTitle = new Label("Steps");
        stepsTitle.getStyleClass().add("algo-section-label");
        VBox stepsList = new VBox(6.0);
        if (steps.isEmpty()) {
            Label sameNode = new Label("Already at destination.");
            sameNode.setWrapText(true);
            sameNode.getStyleClass().add("algo-step-text");
            stepsList.getChildren().add(sameNode);
        } else {
            for (int i = 0; i < steps.size(); i++) {
                stepsList.getChildren().add(createStepRow(i + 1, steps.get(i)));
            }
        }
        body.getChildren().addAll(stepsTitle, stepsList);

        VBox summaryBox = new VBox(6.0);
        summaryBox.getStyleClass().add("algo-summary-box");
        summaryBox.getChildren().addAll(
                createSummaryRow("Stops", String.valueOf(steps.size())),
                createSummaryRow(
                        "Total Distance",
                        String.format(Locale.ROOT, "%.1f m", totalDistanceMeters)));
        if (weightedCost != null) {
            summaryBox.getChildren().add(createSummaryRow(
                    "Weighted Cost",
                    String.format(Locale.ROOT, "%.1f", weightedCost)));
        }
        body.getChildren().add(summaryBox);
    }

    private static HBox createStepRow(int index, RouteStep step) {
        Label stepLabel = new Label(index + ". " + step.fromName() + " \u2192 " + step.toName());
        stepLabel.setWrapText(true);
        stepLabel.setMaxWidth(Double.MAX_VALUE);
        stepLabel.getStyleClass().add("algo-step-text");
        HBox.setHgrow(stepLabel, Priority.ALWAYS);

        String distText = step.distanceMeters() == null
                ? "N/A"
                : String.format(Locale.ROOT, "%.1f m", step.distanceMeters());
        Label distBadge = new Label(distText);
        distBadge.setMinWidth(Region.USE_PREF_SIZE);
        distBadge.getStyleClass().add("algo-distance-pill");

        HBox row = new HBox(8.0, stepLabel, distBadge);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("algo-step-row");
        return row;
    }

    private static HBox createSummaryRow(String label, String value) {
        Label keyLabel = new Label(label);
        keyLabel.getStyleClass().add("algo-summary-label");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label valueLabel = new Label(value);
        valueLabel.getStyleClass().add("algo-summary-value");

        HBox row = new HBox(8.0, keyLabel, spacer, valueLabel);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static void renderMessage(VBox body, String message) {
        body.getChildren().clear();
        Label label = new Label(message);
        label.setWrapText(true);
        label.getStyleClass().add("algo-empty-text");
        body.getChildren().add(label);
    }

    private static List<RouteStep> buildStepsFromNodes(Graph graph, List<String> nodeIds) {
        List<RouteStep> steps = new ArrayList<>();
        for (int i = 1; i < nodeIds.size(); i++) {
            String from = nodeIds.get(i - 1);
            String to = nodeIds.get(i);
            Edge edge = findEdge(graph, from, to);
            steps.add(new RouteStep(
                    displayName(graph, from, null),
                    displayName(graph, to, null),
                    edge == null ? null : edge.distance()));
        }
        return steps;
    }

    private static double sumStepDistances(List<RouteStep> steps) {
        double total = 0.0;
        for (RouteStep step : steps) {
            if (step.distanceMeters() != null) {
                total += step.distanceMeters();
            }
        }
        return total;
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

    private static String displayName(Graph graph, String nodeId, String fallbackName) {
        String name = graph.containsNode(nodeId) ? graph.nodeName(nodeId) : fallbackName;
        if (name == null || name.isBlank()) {
            return nodeId;
        }
        return name;
    }
}
