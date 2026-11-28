package com.dion.SmartCampusNavigation.algorithms;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

import com.dion.SmartCampusNavigation.graph.Graph;
import com.dion.SmartCampusNavigation.model.Edge;

/** Breadth-First Search using a LinkedList as the queue. */
public class BFS {

    /** Returns building IDs in the order they are visited. */
    public static String[] traverse(Graph graph, String start) {
        List<String> order = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        Queue<String> queue = new LinkedList<>();

        queue.add(start);
        visited.add(start);

        while (!queue.isEmpty()) {
            String current = queue.poll();
            order.add(current);
            for (Edge e : graph.outgoingEdges(current)) {
                if (visited.add(e.toNodeId())) {
                    queue.add(e.toNodeId());
                }
            }
        }
        return order.toArray(new String[0]);
    }

    /** Route with the fewest stops (not shortest distance). Empty array if unreachable. */
    public static String[] findRoute(Graph graph, String start, String end) {
        Map<String, String> parent = new HashMap<>();
        Queue<String> queue = new LinkedList<>();

        queue.add(start);
        parent.put(start, null);

        while (!queue.isEmpty()) {
            String current = queue.poll();
            if (current.equals(end)) break;
            for (Edge e : graph.outgoingEdges(current)) {
                if (!parent.containsKey(e.toNodeId())) {
                    parent.put(e.toNodeId(), current);
                    queue.add(e.toNodeId());
                }
            }
        }

        if (!parent.containsKey(end)) return new String[0];

        LinkedList<String> route = new LinkedList<>();
        for (String at = end; at != null; at = parent.get(at)) {
            route.addFirst(at);
        }
        return route.toArray(new String[0]);
    }
}