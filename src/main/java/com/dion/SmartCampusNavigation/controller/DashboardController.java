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
import javafx.scene.control.Tooltip;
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
    // These IDs may refer to any database node, not only a building. This is
    // what lets a user select junctions directly on the map.
    private String selectedStartId;
    private String selectedDestinationId;

    @FXML
    private void onHome(ActionEvent event) throws IOException {
        Parent home = FXMLLoader.load(getClass().getResource("/fxml/main.fxml"));
        ((Node) event.getSource()).getScene().setRoot(home);
    }

    @FXML
    private void onDashboard() {
        // The dashboard is already open. This handler keeps the sidebar action connected.
    }

    @FXML
    private void onDijkstra(ActionEvent event) throws IOException {
        navigate(event, "/fxml/DijkstraAlgo.fxml");
    }

    @FXML
    private void onBfs(ActionEvent event) throws IOException {
        navigate(event, "/fxml/BFSAlgo.fxml");
    }

    @FXML
    private void onDfs(ActionEvent event) throws IOException {
        navigate(event, "/fxml/DFSAlgo.fxml");
    }

    @FXML
    private void onHelp(ActionEvent event) throws IOException {
        navigate(event, "/fxml/help.fxml");
    }

    @FXML
    private void onSettings(ActionEvent event) throws IOException {
        navigate(event, "/fxml/settings.fxml");
    }

    private static void navigate(ActionEvent event, String resource) throws IOException {
        Parent page = FXMLLoader.load(DashboardController.class.getResource(resource));
        ((Node) event.getSource()).getScene().setRoot(page);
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
        currentLocation.valueProperty().addListener((observable, oldValue, newValue) ->
                selectedStartId = newValue == null ? null : newValue.buildingId());
        destination.valueProperty().addListener((observable, oldValue, newValue) ->
                selectedDestinationId = newValue == null ? null : newValue.buildingId());
        findRoute.setDisable(!connected);

        Map<String, String> names = new HashMap<>();
        mapLoader.nodes.forEach(node -> names.put(node.id(), node.name()));
        buildings.forEach(building -> names.put(building.buildingId(), building.buildingName()));
        buildingNames = Map.copyOf(names);
    }

    private void onMapNodeClicked(MapNode node) {
        Building selected = new Building(node.id(), buildingNames.getOrDefault(node.id(), node.name()));
        if (selectedStartId == null || selectedDestinationId != null) {
            if (currentLocation.getItems().stream()
                    .anyMatch(building -> building.buildingId().equals(node.id()))) {
                currentLocation.setValue(selected);
            } else {
                currentLocation.setValue(null);
                selectedStartId = node.id();
            }
            destination.setValue(null);
            selectedDestinationId = null;
            map.clearSelection();
            map.setStartNode(node);
            routeResult.setText("Current location: " + selected.buildingName()
                    + ". Select a destination.");
            return;
        }

        if (destination.getItems().stream()
                .anyMatch(building -> building.buildingId().equals(node.id()))) {
            destination.setValue(selected);
        } else {
            destination.setValue(null);
            selectedDestinationId = node.id();
        }
        onFindRoute();
    }

    @FXML
    private void onFindRoute() {
        Building start = currentLocation.getValue();
        Building end = destination.getValue();
        String startId = selectedStartId != null
                ? selectedStartId
                : start == null ? null : start.buildingId();
        String endId = selectedDestinationId != null
                ? selectedDestinationId
                : end == null ? null : end.buildingId();
        if (startId == null || endId == null) {
            routeResult.setText("Select both a current building and a destination.");
            return;
        }
        map.setStartNode(mapNodes.get(startId));
        map.setEndNode(mapNodes.get(endId));
        try {
            if (!routeServices.testConnection()) {
                map.setRoute(List.of());
                routeResult.setText("SQLite connection check failed.");
                return;
            }
            // The database graph is the routing source of truth. IDs selected
            // from the map can therefore be junctions as well as buildings.
            Dijkstra.Path route = routeServices.findGraphRoute(
                    startId, endId, Dijkstra.Mode.WALKING);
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
            String startName = buildingNames.getOrDefault(startId, startId);
            String destinationName = buildingNames.getOrDefault(endId, endId);
            routeResult.setText("From: " + startName + "\n"
                    + "To: " + destinationName + "\n"
                    + "Distance: " + String.format(java.util.Locale.ROOT, "%.1f m",
                    route.realDistanceMeters()) + "\n"
                    + "Route: " + pathText);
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
                String text = empty || building == null ? null : building.buildingName();
                setText(text);
                setTooltip(text == null ? null : new Tooltip(text));
            }
        };
    }
}
