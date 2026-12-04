package com.dion.SmartCampusNavigation.services;

import com.dion.SmartCampusNavigation.algorithms.Dijkstra;

/**
 * Holds the currently selected route endpoints and travel mode from the
 * Dashboard so the Algorithms view stays synchronized with the route finder.
 */
public final class RouteSelectionState {
    private static String startNodeId;
    private static String startNodeName;
    private static String destinationNodeId;
    private static String destinationNodeName;
    private static Dijkstra.Mode mode = Dijkstra.Mode.WALKING;

    private RouteSelectionState() {
    }

    public static void setStart(String nodeId, String nodeName) {
        startNodeId = normalize(nodeId);
        startNodeName = normalize(nodeName);
    }

    public static void setDestination(String nodeId, String nodeName) {
        destinationNodeId = normalize(nodeId);
        destinationNodeName = normalize(nodeName);
    }

    public static void setRoute(
            String startId, String startName,
            String destId, String destName) {
        setStart(startId, startName);
        setDestination(destId, destName);
    }

    public static void setMode(Dijkstra.Mode selectedMode) {
        mode = selectedMode == null ? Dijkstra.Mode.WALKING : selectedMode;
    }

    public static Dijkstra.Mode getMode() {
        return mode;
    }

    public static void clearDestination() {
        destinationNodeId = null;
        destinationNodeName = null;
    }

    public static String getStartNodeId() {
        return startNodeId;
    }

    public static String getStartNodeName() {
        return startNodeName;
    }

    public static String getDestinationNodeId() {
        return destinationNodeId;
    }

    public static String getDestinationNodeName() {
        return destinationNodeName;
    }

    public static boolean hasCompleteSelection() {
        return startNodeId != null && destinationNodeId != null;
    }

    private static String normalize(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
