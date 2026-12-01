package com.dion.SmartCampusNavigation.graph;

import com.dion.SmartCampusNavigation.model.Edge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class Graph {
    private final Map<String, List<Edge>> outgoingEdges = new LinkedHashMap<>();
    private final Map<String, String> nodeNames = new LinkedHashMap<>();
    private final Map<String, Boolean> passThrough = new LinkedHashMap<>();

    public void addNode(String nodeId) {
        addNode(nodeId, nodeId, true);
    }

    public void addNode(String nodeId, String nodeName, boolean canPassThrough) {
        if (nodeId == null || nodeId.isBlank()) {
            throw new IllegalArgumentException("Node ID cannot be blank");
        }
        outgoingEdges.computeIfAbsent(nodeId, ignored -> new ArrayList<>());
        nodeNames.put(nodeId, nodeName);
        passThrough.put(nodeId, canPassThrough);
    }

    public void addDirectedEdge(Edge edge) {
        Objects.requireNonNull(edge, "edge");
        if (!containsNode(edge.fromNodeId())) {
            addNode(edge.fromNodeId());
        }
        if (!containsNode(edge.toNodeId())) {
            addNode(edge.toNodeId());
        }
        outgoingEdges.get(edge.fromNodeId()).add(edge);
    }

    public List<Edge> outgoingEdges(String nodeId) {
        return List.copyOf(outgoingEdges.getOrDefault(nodeId, List.of()));
    }

    public Set<String> nodeIds() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(outgoingEdges.keySet()));
    }

    public boolean containsNode(String nodeId) {
        return outgoingEdges.containsKey(nodeId);
    }

    public String nodeName(String nodeId) {
        return nodeNames.getOrDefault(nodeId, nodeId);
    }

    public boolean canPassThrough(String nodeId) {
        return passThrough.getOrDefault(nodeId, true);
    }

}
