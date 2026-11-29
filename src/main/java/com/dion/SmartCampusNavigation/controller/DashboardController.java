package com.dion.SmartCampusNavigation.controller;

import com.dion.SmartCampusNavigation.MapCanvas;
import com.dion.SmartCampusNavigation.MapLoader;
import com.dion.SmartCampusNavigation.MapNode;
import com.dion.SmartCampusNavigation.algorithms.Dijkstra;
import com.dion.SmartCampusNavigation.data.CampusDataLoader;
import com.dion.SmartCampusNavigation.model.Building;
import com.dion.SmartCampusNavigation.services.RouteServices;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.layout.StackPane;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class DashboardController {
    @FXML private StackPane mapContainer;
    @FXML private Label connectionStatus;
    @FXML private ComboBox<Building> currentLocation;
    @FXML private ComboBox<Building> destination;
    @FXML private Button findRoute;
    @FXML private Label routeResult;

    private final MapCanvas map = new MapCanvas();
    private final MapLoader mapLoader = new MapLoader();
    private RouteServices routeServices;
    private Map<String, MapNode> mapNodes = Map.of();
    private Map<String, String> buildingNames = Map.of();

    @FXML
    private void onHome(ActionEvent event) throws IOException {
        Parent home = FXMLLoader.load(getClass().getResource("/fxml/main.fxml"));
        ((Node) event.getSource()).getScene().setRoot(home);
    }

    @FXML
    private void initialize() {
        Map<String, MapNode> nodesById = new HashMap<>();
        for (MapNode node : mapLoader.nodes) {
            nodesById.put(node.id(), node);
        }
        mapNodes = Map.copyOf(nodesById);
        map.setMapData(mapLoader.nodes, mapLoader.roads, mapLoader.buildings);
        map.setOnNodeClicked(this::onMapNodeClicked);
        mapContainer.getChildren().add(0, map);

        CampusDataLoader dataLoader = new CampusDataLoader();
        routeServices = new RouteServices(dataLoader);
        List<Building> buildings = List.of();
        boolean connected = false;

        try {
            dataLoader.initializeAndLoad();
            connected = routeServices.testConnection();
            if (connected) {
                buildings = routeServices.listBuildings();
            }
            connectionStatus.setText(connected
                    ? "Connected to SQLite; campus CSV data loaded."
                    : "SQLite connection check failed.");
        } catch (SQLException | IOException exception) {
            connectionStatus.setText("SQLite connection failed: " + exception.getMessage());
        }

        currentLocation.getItems().setAll(buildings);
        destination.getItems().setAll(buildings);
        buildingNames = buildings.stream().collect(
                Collectors.toMap(Building::buildingId, Building::buildingName));
        currentLocation.setCellFactory(list -> createBuildingCell());
        currentLocation.setButtonCell(createBuildingCell());
        destination.setCellFactory(list -> createBuildingCell());
        destination.setButtonCell(createBuildingCell());
        findRoute.setDisable(!connected);

        Map<String, String> names = new HashMap<>();
        mapLoader.nodes.forEach(node -> names.put(node.id(), node.name()));
        buildings.forEach(building -> names.put(building.buildingId(), building.buildingName()));
        buildingNames = Map.copyOf(names);
    }

    private void onMapNodeClicked(MapNode node) {
        Building selected = new Building(node.id(), buildingNames.getOrDefault(node.id(), node.name()));
        if (currentLocation.getValue() == null || destination.getValue() != null) {
            currentLocation.setValue(selected);
            destination.setValue(null);
            map.clearSelection();
            map.setStartNode(node);
            routeResult.setText("Current location: " + selected.buildingName()
                    + ". Select a destination.");
            return;
        }

        destination.setValue(selected);
        onFindRoute();
    }

    @FXML
    private void onFindRoute() {
        Building start = currentLocation.getValue();
        Building end = destination.getValue();
        if (start == null || end == null) {
            routeResult.setText("Select both a current building and a destination.");
            return;
        }
        map.setStartNode(mapNodes.get(start.buildingId()));
        map.setEndNode(mapNodes.get(end.buildingId()));
        try {
            if (!routeServices.testConnection()) {
                map.setRoute(List.of());
                routeResult.setText("SQLite connection check failed.");
                return;
            }
            Dijkstra.Path route = routeServices.findBuildingRoute(
                    start.buildingId(), end.buildingId());
            if (!route.isReachable()) {
                map.setRoute(List.of());
                routeResult.setText("No route found between those buildings.");
                return;
            }
            List<MapNode> mapRoute = new ArrayList<>();
            for (String nodeId : route.nodeIds()) {
                MapNode node = mapNodes.get(nodeId);
                if (node == null) {
                    map.setRoute(List.of());
                    routeResult.setText("Map data is missing route node: " + nodeId);
                    return;
                }
                mapRoute.add(node);
            }
            map.setRoute(mapRoute);
            String pathText = route.nodeIds().stream()
                    .map(nodeId -> buildingNames.getOrDefault(nodeId, nodeId))
                    .collect(Collectors.joining(" -> "));
            String costText;
            if (route.nodeIds().size() == 1) {
                costText = "Path cost: 0 (same building)";
            } else if (route.usesOnlyTemporaryWeights()) {
                costText = "Temporary edge cost: " + route.totalCost()
                        + " pathway edges (not physical distance)";
            } else if (route.usesTemporaryWeights()) {
                costText = "Weighted path cost: " + route.totalCost()
                        + " (missing distances use 1; not physical distance)";
            } else {
                costText = "Path cost: " + route.totalCost() + " CSV distance units";
            }
            routeResult.setText("Route: " + pathText + "\n" + costText);
        } catch (SQLException exception) {
            map.setRoute(List.of());
            routeResult.setText("Unable to find route: " + exception.getMessage());
        }
    }

    private static ListCell<Building> createBuildingCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(Building building, boolean empty) {
                super.updateItem(building, empty);
                setText(empty || building == null ? null : building.buildingName());
            }
        };
    }
}
