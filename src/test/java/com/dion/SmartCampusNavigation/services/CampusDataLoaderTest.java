package com.dion.SmartCampusNavigation.services;

import com.dion.SmartCampusNavigation.algorithms.Dijkstra;
import com.dion.SmartCampusNavigation.data.CampusDataLoader;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertThrows;

public class CampusDataLoaderTest {
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void csvSupportsTheFiveDeclaredRouteExamples() throws IOException, SQLException {
        Path databaseFile = temporaryFolder.newFile("campus.db").toPath();
        CampusDataLoader loader = new CampusDataLoader("jdbc:sqlite:" + databaseFile);
        loader.initializeAndLoad();
        RouteServices routes = new RouteServices(loader);

        assertGraphRoute(routes, "P1", "ZONTA", Dijkstra.Mode.WALKING,
                List.of("P1", "P2", "P3", "KIOSK", "ZONTA"), 69.0);
        assertGraphRoute(routes, "R1", "ZONTA", Dijkstra.Mode.VEHICLE,
                List.of("R1", "R2", "R3", "R4", "P3", "KIOSK", "ZONTA"), 71.0);
        assertGraphRoute(routes, "R1", "BLDG-BUS", Dijkstra.Mode.VEHICLE,
                List.of("R1", "R2", "R3", "ENGR-G", "J2", "J3", "J4", "BLDG-BUS"),
                109.0);
        assertGraphRoute(routes, "GYM", "CAN", Dijkstra.Mode.WALKING,
                List.of("GYM", "J1", "J2", "ENGR-G", "R3", "R2", "R1", "P1", "GH", "CAN"),
                86.0);
        assertGraphRoute(routes, "GYM", "CAN", Dijkstra.Mode.VEHICLE,
                List.of("GYM", "J1", "J2", "ENGR-G", "R3", "R2", "R1", "P1", "GH", "CAN"),
                86.0);
    }

    @Test
    public void listsMissingDistancesAndSkipsThemInRouting() throws IOException, SQLException {
        Path databaseFile = temporaryFolder.newFile("missing-distances.db").toPath();
        CampusDataLoader loader = new CampusDataLoader("jdbc:sqlite:" + databaseFile);
        loader.initializeAndLoad();
        RouteServices routes = new RouteServices(loader);

        assertEquals(
                List.of("P2 - R3"),
                routes.missingDistanceEdges());
        assertTrue(routes.findBuildingRoute(
                "MAIN-ENT", "ZONTA", Dijkstra.Mode.WALKING).isReachable());
    }

    @Test
    public void gateCanReachBusinessBuildingUsingTheLabeledRouteDistances()
            throws IOException, SQLException {
        Path databaseFile = temporaryFolder.newFile("gate-route.db").toPath();
        CampusDataLoader loader = new CampusDataLoader("jdbc:sqlite:" + databaseFile);
        loader.initializeAndLoad();
        RouteServices routes = new RouteServices(loader);

        Dijkstra.Path route = routes.findRoute(
                "MAIN-ENT", "BLDG-BUS", Dijkstra.Mode.VEHICLE);
        Dijkstra.Path walkingRoute = routes.findRoute(
                "MAIN-ENT", "BLDG-BUS", Dijkstra.Mode.WALKING);

        assertEquals(List.of(
                "MAIN-ENT", "R1", "R2", "R3", "ENGR-G", "J2", "J3", "J4", "BLDG-BUS"),
                route.nodeIds());
        assertEquals(109.0, route.realDistanceMeters(), 0.0);
        assertTrue(walkingRoute.isReachable());
        assertEquals(109.0, walkingRoute.realDistanceMeters(), 0.0);
    }

    @Test
    public void maintenanceUsesTheDirectAquariumConnection()
            throws IOException, SQLException {
        Path databaseFile = temporaryFolder.newFile("maintenance-aquarium.db").toPath();
        CampusDataLoader loader = new CampusDataLoader("jdbc:sqlite:" + databaseFile);
        loader.initializeAndLoad();
        RouteServices routes = new RouteServices(loader);

        Dijkstra.Path route = routes.findBuildingRoute(
                "MNT", "AQUA", Dijkstra.Mode.WALKING);

        assertEquals(List.of("MNT", "AQUA"), route.nodeIds());
        assertEquals(5.0, route.realDistanceMeters(), 0.0);
    }

    @Test
    public void aBuildingCanBeAnEndpointButNotAPassThroughNode()
            throws IOException, SQLException {
        Path databaseFile = temporaryFolder.newFile("pass-through.db").toPath();
        CampusDataLoader loader = new CampusDataLoader("jdbc:sqlite:" + databaseFile);
        loader.initializeAndLoad();
        RouteServices routes = new RouteServices(loader);

        assertEquals(List.of("MAIN-ENT"), routes.findBuildingRoute(
                "MAIN-ENT", "MAIN-ENT", Dijkstra.Mode.WALKING).nodeIds());
        assertFalse(routes.listNodes().stream()
                .filter(node -> node.nodeId().equals("GYM"))
                .findFirst()
                .orElseThrow()
                .passThrough());
        assertGraphRoute(routes, "J1", "J3", Dijkstra.Mode.VEHICLE,
                List.of("J1", "J2", "J3"), 40.0);
    }

    @Test
    public void locationSearchUsesCsvDetailsAndRoutesToItsContainingBuilding()
            throws IOException, SQLException {
        Path databaseFile = temporaryFolder.newFile("location-search.db").toPath();
        CampusDataLoader loader = new CampusDataLoader("jdbc:sqlite:" + databaseFile);
        loader.initializeAndLoad();
        RouteServices routes = new RouteServices(loader);

        var matches = routes.searchLocations("Registrar's Office");

        assertEquals(1, matches.size());
        assertEquals("Admission/Registrar's Office", matches.get(0).location().locationName());
        assertEquals("Building A", matches.get(0).buildingName());
        assertEquals("1", matches.get(0).location().floor());
        assertEquals("A101", matches.get(0).location().room());

        Dijkstra.Path route = routes.findRoute(
                matches.get(0).location().locationId(), "BLDG-BUS", Dijkstra.Mode.VEHICLE);
        assertTrue(route.isReachable());
        assertEquals("BLDG-A", route.nodeIds().get(0));
        assertEquals("BLDG-BUS", route.nodeIds().get(route.nodeIds().size() - 1));
        assertThrows(IllegalArgumentException.class,
                () -> routes.findRoute("P1", "BLDG-BUS", Dijkstra.Mode.VEHICLE));
    }

    private static void assertGraphRoute(
            RouteServices routes,
            String start,
            String end,
            Dijkstra.Mode mode,
            List<String> expectedNodes,
            double expectedMeters) throws SQLException {
        Dijkstra.Path route = routes.findGraphRoute(start, end, mode);
        assertTrue(route.isReachable());
        assertEquals(expectedNodes, route.nodeIds());
        assertEquals(expectedMeters, route.realDistanceMeters(), 0.0);
    }
}
