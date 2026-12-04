package com.dion.SmartCampusNavigation.algorithms;

import com.dion.SmartCampusNavigation.graph.Graph;
import com.dion.SmartCampusNavigation.model.Edge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;

public class Dijkstra {
    public enum Mode {
        WALKING,
        VEHICLE
    }

    // Keep route-mode tuning together so the CSV distances remain real meters.
    private static final Map<Mode, Map<Edge.RoadType, Double>> MODE_MULTIPLIERS = Map.of(
            Mode.WALKING, Map.of(
                    Edge.RoadType.PATHWAY, 1.0,
                    Edge.RoadType.BOTH, 1.0,
                    Edge.RoadType.ROAD, 2.0),
            Mode.VEHICLE, Map.of(
                    Edge.RoadType.ROAD, 1.0,
                    Edge.RoadType.BOTH, 1.0,
                    Edge.RoadType.PATHWAY, 5.0));

    public record Path(List<String> nodeIds, double realDistanceMeters, double weightedCost) {
        public Path {
            nodeIds = List.copyOf(nodeIds);
        }

        public boolean isReachable() {
            return !nodeIds.isEmpty();
        }

        public static Path unreachable() {
            return new Path(List.of(), Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
        }
    }

    private record Candidate(String nodeId, double cost) {
    }

    public Path findShortestPath(Graph graph, String source, String destination) {
        return findShortestPath(graph, source, destination, Mode.WALKING);
    }

    public Path findShortestPath(Graph graph, String source, String destination, Mode mode) {
        Objects.requireNonNull(graph, "graph");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(destination, "destination");
        Objects.requireNonNull(mode, "mode");

        if (!graph.containsNode(source) || !graph.containsNode(destination)) {
            return Path.unreachable();
        }
        if (source.equals(destination)) {
            return new Path(List.of(source), 0, 0);
        }

        Map<String, Double> distances = new HashMap<>();
        Map<String, String> previousNodes = new HashMap<>();
        Map<String, Double> realDistances = new HashMap<>();
        for (String nodeId : graph.nodeIds()) {
            distances.put(nodeId, Double.POSITIVE_INFINITY);
            realDistances.put(nodeId, Double.POSITIVE_INFINITY);
        }
        distances.put(source, 0.0);
        realDistances.put(source, 0.0);

        PriorityQueue<Candidate> pending = new PriorityQueue<>(
                Comparator.comparingDouble(Candidate::cost).thenComparing(Candidate::nodeId));
        pending.add(new Candidate(source, 0));

        while (!pending.isEmpty()) {
            Candidate current = pending.remove();
            if (Double.compare(current.cost(), distances.get(current.nodeId())) != 0) {
                continue;
            }
            if (current.nodeId().equals(destination)) {
                break;
            }
            if (!current.nodeId().equals(source) && !graph.canPassThrough(current.nodeId())) {
                continue;
            }

            for (Edge edge : graph.outgoingEdges(current.nodeId())) {
                if (edge.distance() == null) {
                    continue;
                }
                double candidateCost = current.cost() + edge.distance()
                        * MODE_MULTIPLIERS.get(mode).get(edge.roadType());
                if (candidateCost < distances.get(edge.toNodeId())) {
                    distances.put(edge.toNodeId(), candidateCost);
                    realDistances.put(
                            edge.toNodeId(),
                            realDistances.get(current.nodeId()) + edge.distance());
                    previousNodes.put(edge.toNodeId(), current.nodeId());
                    pending.add(new Candidate(edge.toNodeId(), candidateCost));
                }
            }
        }

        double totalCost = distances.get(destination);
        if (!Double.isFinite(totalCost)) {
            return Path.unreachable();
        }

        List<String> reversedPath = new ArrayList<>();
        String current = destination;
        reversedPath.add(current);
        while (!current.equals(source)) {
            String previous = previousNodes.get(current);
            if (previous == null) {
                return Path.unreachable();
            }
            current = previous;
            reversedPath.add(current);
        }
        Collections.reverse(reversedPath);
        return new Path(reversedPath, realDistances.get(destination), totalCost);
    }
}
