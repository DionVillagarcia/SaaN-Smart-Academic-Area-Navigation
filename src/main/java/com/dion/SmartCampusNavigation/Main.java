package com.dion.SmartCampusNavigation;

import com.dion.SmartCampusNavigation.algorithms.Dijkstra;
import com.dion.SmartCampusNavigation.data.CampusDataLoader;
import com.dion.SmartCampusNavigation.model.Building;
import com.dion.SmartCampusNavigation.model.Location;
import com.dion.SmartCampusNavigation.model.LocationDirectoryEntry;
import com.dion.SmartCampusNavigation.services.RouteServices;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

public class Main extends Application {
    private record RouteOption(String optionId, String label, String buildingId) {
    }

    @Override
    public void start(Stage stage) {
        CampusDataLoader dataLoader = new CampusDataLoader();
        RouteServices routeServices = new RouteServices(dataLoader);
        Label connectionStatus = new Label();
        List<Building> buildings = List.of();
        List<LocationDirectoryEntry> locations = List.of();
        boolean connected;
        try {
            dataLoader.initializeAndLoad();
            connected = routeServices.testConnection();
            if (connected) {
                buildings = routeServices.listBuildings();
                locations = routeServices.listLocations();
            }
            connectionStatus.setText(connected
                    ? "Campus CSV data loaded."
                    : "SQLite connection check failed.");
        } catch (SQLException | IOException exception) {
            connected = false;
            connectionStatus.setText("Campus data failed to load: " + exception.getMessage());
        }

        Map<String, String> buildingNames = new LinkedHashMap<>();
        Map<String, RouteOption> buildingOptions = new HashMap<>();
        List<RouteOption> routeOptions = new ArrayList<>();
        for (Building building : buildings) {
            buildingNames.put(building.buildingId(), building.buildingName());
            RouteOption option = new RouteOption(
                    building.buildingId(), building.buildingName(), building.buildingId());
            routeOptions.add(option);
            buildingOptions.put(building.buildingId(), option);
        }
        for (LocationDirectoryEntry entry : locations) {
            Location location = entry.location();
            routeOptions.add(new RouteOption(
                    location.locationId(),
                    location.locationName() + " — " + entry.buildingName()
                            + formatLocationDetails(location),
                    location.buildingId()));
        }
        Map<String, String> visibleBuildingNames = Map.copyOf(buildingNames);
        Map<String, RouteOption> visibleBuildingOptions = Map.copyOf(buildingOptions);
        List<RouteOption> selectableDestinations = List.copyOf(routeOptions);

        MapLoader mapLoader = new MapLoader();
        MapCanvas map = new MapCanvas();
        map.setMapData(mapLoader.nodes, mapLoader.roads, mapLoader.buildings);
        Map<String, MapNode> mapNodes = new HashMap<>();
        for (MapNode node : mapLoader.nodes) {
            mapNodes.put(node.id(), node);
        }

        ComboBox<RouteOption> startNode = createRouteDropdown("Select a building or location");
        ComboBox<RouteOption> destinationNode = createRouteDropdown("Select a building or location");
        startNode.getItems().setAll(selectableDestinations);
        destinationNode.getItems().setAll(selectableDestinations);
        startNode.setDisable(!connected);
        destinationNode.setDisable(!connected);

        ToggleGroup modes = new ToggleGroup();
        ToggleButton walking = new ToggleButton("Walking");
        ToggleButton vehicle = new ToggleButton("Vehicle");
        walking.setToggleGroup(modes);
        vehicle.setToggleGroup(modes);
        walking.setSelected(true);
        modes.selectedToggleProperty().addListener((property, previous, selected) -> {
            if (selected == null) {
                modes.selectToggle(previous);
            }
        });
        walking.setDisable(!connected);
        vehicle.setDisable(!connected);

        Label routeResult = new Label("Choose a mode and valid start and destination.");
        routeResult.setWrapText(true);
        Label missingDistanceWarning = new Label();
        missingDistanceWarning.setWrapText(true);
        if (connected) {
            try {
                List<String> missingEdges = routeServices.missingDistanceEdges();
                missingDistanceWarning.setText(missingEdges.isEmpty()
                        ? ""
                        : "Warning: these edges have no distance and are excluded from routing: "
                                + String.join(", ", missingEdges));
            } catch (SQLException exception) {
                missingDistanceWarning.setText(
                        "Unable to check for missing edge distances: " + exception.getMessage());
            }
        }

        Button findRoute = new Button("Find route");
        findRoute.setDisable(!connected);
        findRoute.setOnAction(event -> {
            RouteOption start = startNode.getValue();
            RouteOption end = destinationNode.getValue();
            if (start == null || end == null) {
                routeResult.setText("Select both a start and destination.");
                return;
            }
            Dijkstra.Mode mode = vehicle.isSelected()
                    ? Dijkstra.Mode.VEHICLE
                    : Dijkstra.Mode.WALKING;
            MapNode startMapNode = mapNodes.get(start.buildingId());
            MapNode destinationMapNode = mapNodes.get(end.buildingId());
            map.setStartNode(startMapNode);
            map.setEndNode(destinationMapNode);
            try {
                Dijkstra.Path route = routeServices.findRoute(
                        start.optionId(), end.optionId(), mode);
                if (!route.isReachable()) {
                    map.setRoute(List.of());
                    routeResult.setText("No route found in " + modeLabel(mode)
                            + " mode. Edges with blank distances are not used.");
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
                        .filter(visibleBuildingNames::containsKey)
                        .map(visibleBuildingNames::get)
                        .collect(Collectors.joining(" -> "));
                routeResult.setText("Route: " + pathText
                        + "\nTotal traveled distance: "
                        + String.format(Locale.ROOT, "%.0f m", route.realDistanceMeters())
                        + "\nMode: " + modeLabel(mode)
                        + " | Weighted cost: "
                        + String.format(Locale.ROOT, "%.1f", route.weightedCost()));
            } catch (SQLException exception) {
                routeResult.setText("Unable to find route: " + exception.getMessage());
            }
        });

        TextField locationSearch = new TextField();
        locationSearch.setPromptText("Search by office, facility, room, or building");
        Button searchLocations = new Button("Search locations");
        ListView<LocationDirectoryEntry> searchResults = new ListView<>();
        searchResults.setPrefHeight(180);
        searchResults.setCellFactory(list -> createLocationCell());
        Label directoryStatus = new Label(
                "Search uses the existing locations.csv data. Select a result to set its building as To.");
        directoryStatus.setWrapText(true);
        searchLocations.setDisable(!connected);
        locationSearch.setDisable(!connected);
        searchResults.setDisable(!connected);
        searchLocations.setOnAction(event -> {
            try {
                List<LocationDirectoryEntry> matches =
                        routeServices.searchLocations(locationSearch.getText());
                searchResults.getItems().setAll(matches);
                directoryStatus.setText(matches.isEmpty()
                        ? "No matching locations found."
                        : "Found " + matches.size() + " location(s). Select one to use its building as To.");
            } catch (SQLException exception) {
                directoryStatus.setText("Unable to search locations: " + exception.getMessage());
            }
        });
        searchResults.getSelectionModel().selectedItemProperty().addListener(
                (property, previous, selected) -> {
                    if (selected != null) {
                        RouteOption buildingOption =
                                visibleBuildingOptions.get(selected.location().buildingId());
                        if (buildingOption != null) {
                            destinationNode.setValue(buildingOption);
                            directoryStatus.setText("Destination set to "
                                    + selected.buildingName() + ". Location details: "
                                    + formatLocationDetails(selected.location()).trim());
                        }
                    }
                });

        VBox content = new VBox(
                12,
                new Label("Smart Campus Navigation"),
                connectionStatus,
                new Label("Route mode"),
                new HBox(8, walking, vehicle),
                new Label("From"),
                startNode,
                new Label("To"),
                destinationNode,
                findRoute,
                routeResult,
                missingDistanceWarning,
                new Label("Location Directory"),
                new HBox(8, locationSearch, searchLocations),
                searchResults,
                directoryStatus);
        content.setPadding(new Insets(20));
        ScrollPane scrollPane = new ScrollPane(content);
        scrollPane.setFitToWidth(true);
        scrollPane.setPrefWidth(410);
        BorderPane root = new BorderPane();
        root.setLeft(scrollPane);
        root.setCenter(new StackPane(map));
        stage.setTitle("Smart Campus Navigation");
        stage.setScene(new Scene(root, 1366, 768));
        stage.show();
    }

    private static ComboBox<RouteOption> createRouteDropdown(String prompt) {
        ComboBox<RouteOption> dropdown = new ComboBox<>();
        dropdown.setPromptText(prompt);
        dropdown.setMaxWidth(Double.MAX_VALUE);
        dropdown.setCellFactory(list -> createRouteCell());
        dropdown.setButtonCell(createRouteCell());
        return dropdown;
    }

    private static ListCell<RouteOption> createRouteCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(RouteOption option, boolean empty) {
                super.updateItem(option, empty);
                setText(empty || option == null ? null : option.label());
            }
        };
    }

    private static ListCell<LocationDirectoryEntry> createLocationCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(LocationDirectoryEntry entry, boolean empty) {
                super.updateItem(entry, empty);
                if (empty || entry == null) {
                    setText(null);
                } else {
                    setText(entry.location().locationName() + " — " + entry.buildingName()
                            + formatLocationDetails(entry.location()));
                }
                setWrapText(true);
            }
        };
    }

    private static String formatLocationDetails(Location location) {
        List<String> details = new ArrayList<>();
        if (location.floor() != null && !location.floor().isBlank()) {
            details.add("Floor " + location.floor());
        }
        if (location.room() != null && !location.room().isBlank()) {
            details.add("Room " + location.room());
        }
        return details.isEmpty() ? "" : " (" + String.join(", ", details) + ")";
    }

    private static String modeLabel(Dijkstra.Mode mode) {
        return mode == Dijkstra.Mode.WALKING ? "Walking" : "Vehicle";
    }

    public static void main(String[] args) {
        launch(args);
    }
}
