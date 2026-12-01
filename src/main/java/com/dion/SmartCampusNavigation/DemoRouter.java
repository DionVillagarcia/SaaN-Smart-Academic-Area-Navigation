package com.dion.SmartCampusNavigation;

import java.util.*;

/**
 * PLACEHOLDER for the backend's Dijkstra. It only exists so the frontend can show a route today.
 * When the real implementation is ready, delete this and call theirs; the return type
 * (List<MapNode>, start to end, empty if unreachable) is the contract MapCanvas expects.
 */
public final class DemoRouter {

    private record Entry(MapNode node, double dist) {
    }

    private DemoRouter() {
    }

    public static List<MapNode> shortestPath(List<Road> roads, MapNode from, MapNode to) {
        // Roads are two-way, so register each edge in both directions.
        Map<MapNode, List<Road>> adj = new HashMap<>();
        for (Road r : roads) {
            adj.computeIfAbsent(r.from(), k -> new ArrayList<>()).add(r);
            adj.computeIfAbsent(r.to(), k -> new ArrayList<>()).add(new Road(r.to(), r.from(), r.distance()));
        }

        Map<MapNode, Double> best = new HashMap<>();
        Map<MapNode, MapNode> prev = new HashMap<>();
        PriorityQueue<Entry> queue = new PriorityQueue<>(Comparator.comparingDouble(Entry::dist));
        best.put(from, 0.0);
        queue.add(new Entry(from, 0.0));

        while (!queue.isEmpty()) {
            Entry cur = queue.poll();
            if (cur.dist() > best.getOrDefault(cur.node(), Double.MAX_VALUE)) {
                continue; // stale queue entry
            }
            if (cur.node().equals(to)) {
                break;
            }
            for (Road r : adj.getOrDefault(cur.node(), List.of())) {
                double nd = cur.dist() + r.distance();
                if (nd < best.getOrDefault(r.to(), Double.MAX_VALUE)) {
                    best.put(r.to(), nd);
                    prev.put(r.to(), cur.node());
                    queue.add(new Entry(r.to(), nd));
                }
            }
        }

        if (!from.equals(to) && !prev.containsKey(to)) {
            return List.of(); // unreachable
        }
        LinkedList<MapNode> path = new LinkedList<>();
        for (MapNode n = to; n != null; n = prev.get(n)) {
            path.addFirst(n);
        }
        return path;
    }
}