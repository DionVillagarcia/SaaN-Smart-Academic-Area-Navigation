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

/**
 * Greedy best-first pathfinder.
 *
 * <p>Unlike {@link Dijkstra}, this algorithm ignores the travel-mode multipliers
 * (walking vs vehicle) and uses the raw real-world edge distance as its cost.
 * That means it returns the same physically fastest path whether the user has
 * selected Walking or Vehicle mode.</p>
 *
 * <p>At every step it expands the node with the smallest accumulated real
 * distance from the source — a greedy choice that always follows the shortest
 * available edge first.</p>
 */
public final class Greedy {

    private Greedy() {
    }

    public record Path(List<String> nodeIds, double realDistanceMeters) {
        public Path {
            nodeIds = List.copyOf(nodeIds);
        }

        public boolean isReachable() {
            return !nodeIds.isEmpty();
        }

        public static Path unreachable() {
            return new Path(List.of(), Double.POSITIVE_INFINITY);
        }
    }

    private record Candidate(String nodeId, double cost) {
    }

    /**
     * Finds the fastest path from {@code source} to {@code destination} using a
     * greedy best-first search over real edge distances. Mode is intentionally
     * ignored so the result is identical for walking and vehicle.
     *
     * @param graph        the campus graph
     * @param source       starting node ID
     * @param destination  destination node ID
     * @return the path, or an unreachable path if none exists
     */
    public static Path findFastestPath(Graph graph, String source, String destination) {
        Objects.requireNonNull(graph, "graph");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(destination, "destination");

        if (!graph.containsNode(source) || !graph.containsNode(destination)) {
            return Path.unreachable();
        }
        if (source.equals(destination)) {
            return new Path(List.of(source), 0.0);
        }

        Map<String, Double> bestDistance = new HashMap<>();
        Map<String, String> previousNodes = new HashMap<>();
        for (String nodeId : graph.nodeIds()) {
            bestDistance.put(nodeId, Double.POSITIVE_INFINITY);
        }
        bestDistance.put(source, 0.0);

        PriorityQueue<Candidate> frontier = new PriorityQueue<>(
                Comparator.comparingDouble(Candidate::cost).thenComparing(Candidate::nodeId));
        frontier.add(new Candidate(source, 0.0));

        while (!frontier.isEmpty()) {
            Candidate current = frontier.remove();

            // Skip stale entries.
            if (Double.compare(current.cost(), bestDistance.get(current.nodeId())) != 0) {
                continue;
            }

            if (current.nodeId().equals(destination)) {
                break;
            }

            // Non-pass-through nodes cannot be used as intermediate hops.
            if (!current.nodeId().equals(source) && !graph.canPassThrough(current.nodeId())) {
                continue;
            }

            for (Edge edge : graph.outgoingEdges(current.nodeId())) {
                if (edge.distance() == null) {
                    continue;
                }
                double candidateCost = current.cost() + edge.distance();
                if (candidateCost < bestDistance.get(edge.toNodeId())) {
                    bestDistance.put(edge.toNodeId(), candidateCost);
                    previousNodes.put(edge.toNodeId(), current.nodeId());
                    frontier.add(new Candidate(edge.toNodeId(), candidateCost));
                }
            }
        }

        double totalDistance = bestDistance.get(destination);
        if (!Double.isFinite(totalDistance)) {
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
        return new Path(reversedPath, totalDistance);
    }
}
