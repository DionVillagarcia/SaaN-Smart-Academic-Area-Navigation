package com.dion.SmartCampusNavigation.services;

import com.dion.SmartCampusNavigation.algorithms.Dijkstra;
import com.dion.SmartCampusNavigation.data.CampusDataLoader;
import com.dion.SmartCampusNavigation.graph.Graph;
import com.dion.SmartCampusNavigation.model.Edge;
import com.dion.SmartCampusNavigation.MapLoader;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CampusDataLoaderTest {
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void loadsCsvAndCalculatesRouteThroughSqlite() throws IOException, SQLException {
        Path databaseFile = temporaryFolder.newFile("campus.db").toPath();
        CampusDataLoader loader = new CampusDataLoader("jdbc:sqlite:" + databaseFile);

        loader.initializeAndLoad();

        assertTrue(loader.testConnection());
        RouteServices routes = new RouteServices(loader);
        List<String> buildingNames = routes.listBuildings().stream()
                .map(building -> building.buildingName())
                .toList();
        assertTrue(buildingNames.contains("Engineering Building"));
        assertTrue(buildingNames.contains("Education Building"));
        Dijkstra.Path route = routes.findRouteBetweenLocations(
                "BLDG-ENGR-E101", "BLDG-EDUC-F101");

        assertTrue(route.isReachable());
        assertEquals("BLDG-ENGR", route.nodeIds().get(0));
        assertEquals("BLDG-EDUC", route.nodeIds().get(route.nodeIds().size() - 1));
        assertEquals(route, routes.findRoute("BLDG-ENGR-E101", "BLDG-EDUC"));
        assertEquals(List.of("BLDG-ENGR"),
                routes.findRouteBetweenLocations("BLDG-ENGR-E101", "BLDG-ENGR-E102").nodeIds());
    }

    @Test
    public void currentPathwaysContainTheDiagramWaypointNodes() throws IOException, SQLException {
        Path databaseFile = temporaryFolder.newFile("map-waypoints.db").toPath();
        CampusDataLoader loader = new CampusDataLoader("jdbc:sqlite:" + databaseFile);
        loader.initializeAndLoad();
        RouteServices routes = new RouteServices(loader);

        assertEquals(List.of("MAIN-ENT", "P1"),
                routes.findBuildingRoute("MAIN-ENT", "P1").nodeIds());
        Dijkstra.Path route = routes.findBuildingRoute("MAIN-ENT", "BLDG-BUS");
        assertTrue(route.isReachable());
        assertEquals("MAIN-ENT", route.nodeIds().get(0));
        assertEquals("BLDG-BUS", route.nodeIds().get(route.nodeIds().size() - 1));
        assertTrue(route.nodeIds().contains("P1"));
        assertTrue(route.nodeIds().contains("P2"));
    }

    @Test
    public void currentCsvConnectionsAreReachableInBothDirections() throws IOException, SQLException {
        Path databaseFile = temporaryFolder.newFile("declared-routes.db").toPath();
        CampusDataLoader loader = new CampusDataLoader("jdbc:sqlite:" + databaseFile);
        loader.initializeAndLoad();
        RouteServices routes = new RouteServices(loader);

        assertRouteConnects(routes, "MAIN-ENT", "BLDG-BUS");
        assertRouteConnects(routes, "MAIN-ENT", "AQUA");
        assertRouteConnects(routes, "MAIN-ENT", "CAN");
        assertRouteConnects(routes, "CAN", "BLDG-BUS");
        assertRouteConnects(routes, "BLDG-BUS", "MAIN-ENT");
    }

    @Test
    public void mapDataContainsEveryNodeUsedByTheDatabaseRoute() throws IOException, SQLException {
        Path databaseFile = temporaryFolder.newFile("map-route.db").toPath();
        CampusDataLoader loader = new CampusDataLoader("jdbc:sqlite:" + databaseFile);
        loader.initializeAndLoad();
        Dijkstra.Path route = new RouteServices(loader)
                .findBuildingRoute("MAIN-ENT", "BLDG-BUS");
        List<String> mapNodeIds = new MapLoader().nodes.stream()
                .map(node -> node.id())
                .toList();

        assertTrue(mapNodeIds.containsAll(route.nodeIds()));
    }

    @Test
    public void campusConnectorNodesAlignForStraightEdges() {
        MapLoader mapLoader = new MapLoader();
        double maintenanceX = mapNodeX(mapLoader, "MNT");

        assertEquals(maintenanceX, mapNodeX(mapLoader, "KIOSK"), 0.0);
        assertEquals(maintenanceX, mapNodeX(mapLoader, "ZONTA"), 0.0);
        assertEquals(maintenanceX, mapNodeX(mapLoader, "AQUA"), 0.0);
        assertEquals(mapNodeY(mapLoader, "MNT"), mapNodeY(mapLoader, "BLDG-B"), 0.0);
    }

    @Test
    public void missingDistanceUsesTemporaryWeightAndZeroDistanceRemainsReal() {
        Graph graph = new Graph();
        graph.addDirectedEdge(new Edge("A", "B", 8.0));
        graph.addDirectedEdge(new Edge("A", "C"));
        graph.addDirectedEdge(new Edge("C", "B"));

        Dijkstra.Path path = new Dijkstra().findShortestPath(graph, "A", "B");

        assertEquals(List.of("A", "C", "B"), path.nodeIds());
        assertEquals(2.0, path.totalCost(), 0.0);
        assertTrue(path.usesTemporaryWeights());
        assertTrue(path.usesOnlyTemporaryWeights());
        assertEquals(0.0, new Edge("X", "Y", 0.0).weight(), 0.0);
        assertFalse(new Edge("X", "Y", 0.0).usesTemporaryWeight());
    }

    @Test
    public void migratesExistingSqlitePathwaysTableToRouteNodes() throws IOException, SQLException {
        Path databaseFile = temporaryFolder.newFile("legacy-schema.db").toPath();
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + databaseFile);
             Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("""
                    CREATE TABLE buildings (
                        building_id TEXT PRIMARY KEY,
                        building_name TEXT NOT NULL
                    )
                    """);
            statement.execute("""
                    INSERT INTO buildings VALUES
                        ('MAIN-ENT', 'Main Entrance'), ('GH', 'Guard House')
                    """);
            statement.execute("""
                    CREATE TABLE pathways (
                        from_building_id TEXT NOT NULL,
                        to_building_id TEXT NOT NULL,
                        PRIMARY KEY (from_building_id, to_building_id),
                        FOREIGN KEY (from_building_id) REFERENCES buildings(building_id),
                        FOREIGN KEY (to_building_id) REFERENCES buildings(building_id)
                    )
                    """);
            statement.execute("INSERT INTO pathways VALUES ('MAIN-ENT', 'GH')");
        }

        CampusDataLoader loader = new CampusDataLoader("jdbc:sqlite:" + databaseFile);
        loader.initializeAndLoad();
        RouteServices routes = new RouteServices(loader);

        assertTrue(routes.findBuildingRoute("MAIN-ENT", "BLDG-BUS").usesTemporaryWeights());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnknownLocationIds() throws IOException, SQLException {
        Path databaseFile = temporaryFolder.newFile("unknown-location.db").toPath();
        CampusDataLoader loader = new CampusDataLoader("jdbc:sqlite:" + databaseFile);
        loader.initializeAndLoad();

        new RouteServices(loader).findRouteBetweenLocations("UNKNOWN", "BLDG-EDUC-F101");
    }

    private static void assertRouteConnects(RouteServices routes, String from, String to)
            throws SQLException {
        Dijkstra.Path route = routes.findBuildingRoute(from, to);
        assertTrue(from + " should reach " + to, route.isReachable());
        assertEquals(from, route.nodeIds().get(0));
        assertEquals(to, route.nodeIds().get(route.nodeIds().size() - 1));
    }

    private static double mapNodeX(MapLoader mapLoader, String id) {
        return mapLoader.nodes.stream()
                .filter(node -> node.id().equals(id))
                .findFirst()
                .orElseThrow()
                .x();
    }

    private static double mapNodeY(MapLoader mapLoader, String id) {
        return mapLoader.nodes.stream()
                .filter(node -> node.id().equals(id))
                .findFirst()
                .orElseThrow()
                .y();
    }
}
