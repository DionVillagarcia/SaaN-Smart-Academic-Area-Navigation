package com.dion.SmartCampusNavigation.algorithms;

import com.dion.SmartCampusNavigation.graph.Graph;
import com.dion.SmartCampusNavigation.model.Edge;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DijkstraTest {
    private final Dijkstra dijkstra = new Dijkstra();

    @Test
    public void modeMultipliersChooseDifferentRoutesAndKeepRealMeters() {
        Graph graph = new Graph();
        graph.addDirectedEdge(new Edge("A", "B", 10.0, Edge.RoadType.ROAD));
        graph.addDirectedEdge(new Edge("B", "D", 10.0, Edge.RoadType.ROAD));
        graph.addDirectedEdge(new Edge("A", "C", 13.0, Edge.RoadType.PATHWAY));
        graph.addDirectedEdge(new Edge("C", "D", 13.0, Edge.RoadType.PATHWAY));

        Dijkstra.Path walking = dijkstra.findShortestPath(
                graph, "A", "D", Dijkstra.Mode.WALKING);
        Dijkstra.Path vehicle = dijkstra.findShortestPath(
                graph, "A", "D", Dijkstra.Mode.VEHICLE);

        assertEquals(List.of("A", "C", "D"), walking.nodeIds());
        assertEquals(26.0, walking.realDistanceMeters(), 0.0);
        assertEquals(26.0, walking.weightedCost(), 0.0);
        assertEquals(List.of("A", "B", "D"), vehicle.nodeIds());
        assertEquals(20.0, vehicle.realDistanceMeters(), 0.0);
        assertEquals(20.0, vehicle.weightedCost(), 0.0);
    }

    @Test
    public void ignoresBlankEdgesAndDoesNotPassThroughBuildings() {
        Graph graph = new Graph();
        graph.addNode("A", "Start", false);
        graph.addNode("B", "Building", false);
        graph.addNode("C", "Junction", true);
        graph.addNode("D", "Destination", false);
        graph.addDirectedEdge(new Edge("A", "B", 1.0));
        graph.addDirectedEdge(new Edge("B", "D", 1.0));
        graph.addDirectedEdge(new Edge("A", "C", null));
        graph.addDirectedEdge(new Edge("C", "D", 2.0));

        assertFalse(dijkstra.findShortestPath(
                graph, "A", "D", Dijkstra.Mode.WALKING).isReachable());
        assertTrue(dijkstra.findShortestPath(
                graph, "A", "B", Dijkstra.Mode.WALKING).isReachable());
    }

    @Test
    public void returnsZeroMetersForSameNode() {
        Graph graph = new Graph();
        graph.addNode("A");

        Dijkstra.Path path = dijkstra.findShortestPath(
                graph, "A", "A", Dijkstra.Mode.VEHICLE);

        assertEquals(List.of("A"), path.nodeIds());
        assertEquals(0.0, path.realDistanceMeters(), 0.0);
        assertEquals(0.0, path.weightedCost(), 0.0);
    }
}
