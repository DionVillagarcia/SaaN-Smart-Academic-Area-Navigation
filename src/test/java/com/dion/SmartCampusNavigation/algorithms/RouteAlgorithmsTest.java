package com.dion.SmartCampusNavigation.algorithms;

import com.dion.SmartCampusNavigation.data.CampusDataLoader;
import com.dion.SmartCampusNavigation.graph.Graph;
import com.dion.SmartCampusNavigation.model.Edge;
import com.dion.SmartCampusNavigation.services.RouteSelectionState;
import com.dion.SmartCampusNavigation.services.RouteServices;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class RouteAlgorithmsTest {
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void allFourAlgorithmsFindCampusRouteFromGateToGym() throws IOException, SQLException {
        String dbUrl = "jdbc:sqlite:" + temporaryFolder.newFile("campus-algo-test.db").getAbsolutePath();
        CampusDataLoader loader = new CampusDataLoader(dbUrl);
        loader.initializeAndLoad();
        RouteServices services = new RouteServices(loader);

        Graph graph = services.loadGraph();

        Dijkstra.Path dijkstraPath = new Dijkstra().findShortestPath(
                graph, "MAIN-ENT", "GYM", Dijkstra.Mode.WALKING);
        List<String> bfsPath = BFS.findShortestPath(graph, "MAIN-ENT", "GYM");
        List<String> dfsPath = DFS.findPath(graph, "MAIN-ENT", "GYM");
        PrimMST.RouteResult primResult = PrimMST.findRoute(graph, "MAIN-ENT", "GYM");

        assertTrue(dijkstraPath.isReachable());
        assertEquals("MAIN-ENT", dijkstraPath.nodeIds().get(0));
        assertEquals("GYM", dijkstraPath.nodeIds().get(dijkstraPath.nodeIds().size() - 1));

        assertFalse(bfsPath.isEmpty());
        assertEquals("MAIN-ENT", bfsPath.get(0));
        assertEquals("GYM", bfsPath.get(bfsPath.size() - 1));

        assertFalse(dfsPath.isEmpty());
        assertEquals("MAIN-ENT", dfsPath.get(0));
        assertEquals("GYM", dfsPath.get(dfsPath.size() - 1));

        assertFalse(primResult.path().isEmpty());
        assertEquals("MAIN-ENT", primResult.path().get(0).from);
        assertEquals("GYM", primResult.path().get(primResult.path().size() - 1).to);
        assertTrue(primResult.mst().totalWeight > 0);
    }

    @Test
    public void bfsAndDfsRespectPassThroughRulesAndPrimFindsMinimumSpanningTree() {
        Graph graph = new Graph();
        graph.addNode("A", "Start", false);
        graph.addNode("B", "Blocked Building", false);
        graph.addNode("C", "Pathway", true);
        graph.addNode("D", "End", false);

        graph.addDirectedEdge(new Edge("A", "B", 1.0));
        graph.addDirectedEdge(new Edge("B", "A", 1.0));
        graph.addDirectedEdge(new Edge("B", "D", 1.0));
        graph.addDirectedEdge(new Edge("D", "B", 1.0));
        graph.addDirectedEdge(new Edge("A", "C", 5.0));
        graph.addDirectedEdge(new Edge("C", "A", 5.0));
        graph.addDirectedEdge(new Edge("C", "D", 5.0));
        graph.addDirectedEdge(new Edge("D", "C", 5.0));

        assertEquals(List.of("A", "C", "D"), BFS.findShortestPath(graph, "A", "D"));
        assertEquals(List.of("A", "C", "D"), DFS.findPath(graph, "A", "D"));

        PrimMST.RouteResult mstRoute = PrimMST.findRoute(graph, "A", "D");
        assertEquals(7.0, mstRoute.mst().totalWeight, 0.001);
        assertEquals(2.0, mstRoute.routeDistance(), 0.001);
    }

    @Test
    public void routeSelectionStateTracksAndClearsEndpoints() {
        RouteSelectionState.setRoute("MAIN-ENT", "Gate", "GYM", "Gymnasium Building");
        RouteSelectionState.setMode(Dijkstra.Mode.VEHICLE);
        assertTrue(RouteSelectionState.hasCompleteSelection());
        assertEquals("MAIN-ENT", RouteSelectionState.getStartNodeId());
        assertEquals("Gate", RouteSelectionState.getStartNodeName());
        assertEquals("GYM", RouteSelectionState.getDestinationNodeId());
        assertEquals("Gymnasium Building", RouteSelectionState.getDestinationNodeName());
        assertEquals(Dijkstra.Mode.VEHICLE, RouteSelectionState.getMode());

        RouteSelectionState.setMode(Dijkstra.Mode.WALKING);
        RouteSelectionState.clearDestination();
        assertFalse(RouteSelectionState.hasCompleteSelection());
        assertNull(RouteSelectionState.getDestinationNodeId());
        assertEquals(Dijkstra.Mode.WALKING, RouteSelectionState.getMode());
    }

    @Test
    public void greedyFastestPathIgnoresModeMultipliers() {
        Graph graph = new Graph();
        graph.addNode("A", "Start", false);
        graph.addNode("B", "Road Waypoint", true);
        graph.addNode("C", "Pathway Waypoint", true);
        graph.addNode("D", "End", false);

        graph.addDirectedEdge(new Edge("A", "B", 5.0, Edge.RoadType.ROAD));
        graph.addDirectedEdge(new Edge("B", "D", 5.0, Edge.RoadType.ROAD));
        graph.addDirectedEdge(new Edge("A", "C", 8.0, Edge.RoadType.PATHWAY));
        graph.addDirectedEdge(new Edge("C", "D", 8.0, Edge.RoadType.PATHWAY));

        Greedy.Path fast = Greedy.findFastestPath(graph, "A", "D");
        assertTrue(fast.isReachable());
        assertEquals(List.of("A", "B", "D"), fast.nodeIds());
        assertEquals(10.0, fast.realDistanceMeters(), 0.001);
    }
}
