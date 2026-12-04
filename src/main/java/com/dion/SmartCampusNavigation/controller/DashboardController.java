package com.dion.SmartCampusNavigation.controller;

import com.dion.SmartCampusNavigation.MapCanvas;
import com.dion.SmartCampusNavigation.MapLoader;
import com.dion.SmartCampusNavigation.MapNode;
import com.dion.SmartCampusNavigation.algorithms.Dijkstra;
import com.dion.SmartCampusNavigation.data.CampusDataLoader;
import com.dion.SmartCampusNavigation.model.Building;
import com.dion.SmartCampusNavigation.model.CampusNode;
import com.dion.SmartCampusNavigation.services.RouteServices;
import javafx.event.ActionEvent;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.util.StringConverter;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;
import javafx.scene.input.KeyCode;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

public class DashboardController {
    @FXML private StackPane mapContainer;
    @FXML private Label connectionStatus;
    @FXML private ComboBox<Building> currentLocation;
    @FXML private Label currentLocationSuggestion;
    @FXML private ComboBox<Building> destination;
    @FXML private Label destinationSuggestion;
    @FXML private Button findRoute;
    @FXML private Label routeResult;

    private MapCanvas map;
    private MapLoader mapLoader;
    private RouteServices routeServices;
    private Map<String, MapNode> mapNodes = Map.of();
    private Map<String, String> buildingNames = Map.of();
    private List<Building> availableBuildings = List.of();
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
        // Initialize the map in the same lifecycle pass as the controls so the
        // dashboard always opens with its map layer already attached.
        initializeMap();

        CampusDataLoader dataLoader = new CampusDataLoader();
        routeServices = new RouteServices(dataLoader);
        List<Building> buildings = List.of();
        List<CampusNode> nodes = List.of();
        boolean connected = false;

        try {
            dataLoader.initializeAndLoad();
            connected = routeServices.testConnection();
            if (connected) {
                buildings = routeServices.listBuildings();
                nodes = routeServices.listNodes();
            }
            connectionStatus.setText(connected
                    ? "Connected to SQLite; campus CSV data loaded."
                    : "SQLite connection check failed.");
        } catch (SQLException | IOException exception) {
            connectionStatus.setText("SQLite connection failed: " + exception.getMessage());
        }
        // The route graph is defined by nodes.csv, so expose every graph node
        // in both selectors instead of limiting the controls to building.csv.
        List<Building> routeOptions = (mapLoader == null ? nodes.stream()
                .map(node -> new Building(node.nodeId(), node.nodeName()))
                .toList()
                : mapLoader.nodes.stream()
                .map(node -> new Building(node.id(), node.name()))
                .toList());
        if (routeOptions.isEmpty()) {
            routeOptions = nodes.stream()
                .map(node -> new Building(node.nodeId(), node.nodeName()))
                .toList();
        }
        if (routeOptions.isEmpty()) {
            routeOptions = buildings;
        }
        currentLocation.getItems().setAll(routeOptions);
        destination.getItems().setAll(routeOptions);
        availableBuildings = List.copyOf(routeOptions);
        buildingNames = routeOptions.stream().collect(
                Collectors.toMap(Building::buildingId, Building::buildingName, (first, second) -> first));
        currentLocation.setCellFactory(list -> createBuildingCell());
        currentLocation.setButtonCell(createBuildingCell());
        destination.setCellFactory(list -> createBuildingCell());
        destination.setButtonCell(createBuildingCell());
        configureSearchableDropdown(
                currentLocation, currentLocationSuggestion, "Search current building...");
        configureSearchableDropdown(destination, destinationSuggestion, "Search destination...");
        currentLocation.valueProperty().addListener((observable, oldValue, newValue) ->
                selectedStartId = newValue == null ? null : newValue.buildingId());
        destination.valueProperty().addListener((observable, oldValue, newValue) ->
                selectedDestinationId = newValue == null ? null : newValue.buildingId());
        findRoute.setDisable(!connected);

        Map<String, String> names = new HashMap<>(buildingNames);
        routeOptions.forEach(building -> names.put(building.buildingId(), building.buildingName()));
        buildingNames = Map.copyOf(names);
    }

    private void initializeMap() {
        try {
            map = new MapCanvas();
            mapLoader = new MapLoader();
            Map<String, MapNode> nodesById = new HashMap<>();
            Map<String, String> names = new HashMap<>(buildingNames);
            for (MapNode node : mapLoader.nodes) {
                nodesById.put(node.id(), node);
                names.put(node.id(), node.name());
            }
            mapNodes = Map.copyOf(nodesById);
            buildingNames = Map.copyOf(names);
            map.setMapData(mapLoader.nodes, mapLoader.roads, mapLoader.buildings);
            map.setOnNodeClicked(this::onMapNodeClicked);
            mapContainer.getChildren().add(0, map);
        } catch (RuntimeException exception) {
            connectionStatus.setText("Map data failed to load: " + rootMessage(exception));
        }
    }

    private void configureSearchableDropdown(
            ComboBox<Building> dropdown, Label suggestion, String prompt) {
        boolean[] updatingEditor = {false};
        String[] lastEditorText = {""};
        dropdown.setEditable(true);
        dropdown.setFocusTraversable(true);
        dropdown.setPromptText(prompt);
        dropdown.getEditor().setPromptText(prompt);
        dropdown.getEditor().setEditable(true);
        dropdown.setOnMouseClicked(event -> Platform.runLater(() -> {
            dropdown.getEditor().requestFocus();
            dropdown.getEditor().positionCaret(dropdown.getEditor().getText().length());
        }));
        dropdown.setConverter(new StringConverter<>() {
            @Override
            public String toString(Building building) {
                return building == null ? "" : building.buildingName();
            }

            @Override
            public Building fromString(String text) {
                if (text == null || text.isBlank()) {
                    return null;
                }
                return availableBuildings.stream()
                        .filter(building -> building.buildingId().equalsIgnoreCase(text.trim())
                                || building.buildingName().equalsIgnoreCase(text.trim()))
                        .findFirst()
                        .orElse(null);
            }
        });

        // Keep the editor and the selected value in sync.  Without this,
        // ComboBox's editable editor can replace a selected item with null
        // while the popup is committing the mouse selection.
        dropdown.valueProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue == null || updatingEditor[0]) {
                return;
            }
            setSuggestion(suggestion, null);
            updatingEditor[0] = true;
            try {
                dropdown.getEditor().setText(newValue.buildingName());
                dropdown.getItems().setAll(availableBuildings);
            } finally {
                updatingEditor[0] = false;
            }
        });

        // The popup commits through the selection model. Mirror that commit
        // back into the editor after JavaFX finishes its skin event sequence.
        dropdown.getSelectionModel().selectedItemProperty().addListener(
                (observable, oldValue, newValue) -> {
                    if (newValue == null) {
                        return;
                    }
                    Platform.runLater(() -> {
                        updatingEditor[0] = true;
                        try {
                            lastEditorText[0] = newValue.buildingName();
                            dropdown.getEditor().setText(lastEditorText[0]);
                            setSuggestion(suggestion, null);
                        } finally {
                            updatingEditor[0] = false;
                        }
                    });
                });

        dropdown.getEditor().textProperty().addListener((observable, oldText, newText) -> {
            if (updatingEditor[0]) {
                return;
            }
            String query = newText == null ? "" : newText.trim().toLowerCase(Locale.ROOT);
            lastEditorText[0] = newText == null ? "" : newText;
            updateSuggestion(suggestion, newText);
            Building selected = selectedBuilding(dropdown);
            if (selected != null
                    && !selected.buildingName().equalsIgnoreCase(query)) {
                dropdown.setValue(null);
            }
            filterDropdownItems(dropdown, query);
            if (dropdown.getEditor().isFocused()) {
                Platform.runLater(() -> {
                    if (dropdown.getEditor().isFocused()) {
                        if (dropdown.getItems().isEmpty()) {
                            dropdown.hide();
                        } else if (!dropdown.isShowing()) {
                            dropdown.show();
                        }
                        dropdown.getEditor().requestFocus();
                        dropdown.getEditor().positionCaret(
                                dropdown.getEditor().getText().length());
                    }
                });
            }
        });

        // An exact typed ID/name is committed when the user tabs or clicks
        // into the other route field.
        dropdown.getEditor().focusedProperty().addListener((observable, wasFocused, isFocused) -> {
            if (wasFocused && !isFocused) {
                Platform.runLater(() -> commitEditorSelection(dropdown));
            }
        });

        // Filter when the popup opens as well, so the arrow and keyboard
        // autocomplete always show the same matching node list.
        dropdown.setOnShowing(event -> filterDropdownItems(
                dropdown, dropdown.getEditor().getText()));
        dropdown.setOnShown(event -> Platform.runLater(() -> {
            // The JavaFX skin may select row zero after the popup is shown.
            // Keep the popup open without committing that row implicitly.
            if (!(dropdown.getValue() instanceof Building)) {
                dropdown.getSelectionModel().clearSelection();
                dropdown.setValue(null);
            }
        }));

        // Pressing Enter chooses an exact match, or the only/first filtered
        // result, making keyboard search work as well as mouse selection.
        dropdown.getEditor().setOnKeyPressed(event -> {
            if (event.getCode() != KeyCode.ENTER) {
                return;
            }
            commitEditorSelection(dropdown);
            dropdown.hide();
            event.consume();
        });

        dropdown.setOnAction(event -> commitEditorSelection(dropdown));

        dropdown.setOnHidden(event -> {
            updatingEditor[0] = true;
            try {
                Object value = dropdown.getValue();
                if (value instanceof Building building) {
                    lastEditorText[0] = building.buildingName();
                    setSuggestion(suggestion, null);
                } else {
                    updateSuggestion(suggestion, lastEditorText[0]);
                }
                dropdown.getEditor().setText(lastEditorText[0]);
                dropdown.getItems().setAll(availableBuildings);
            } finally {
                updatingEditor[0] = false;
            }
        });
    }

    private void updateSuggestion(Label label, String query) {
        String buildingName = suggestedBuildingName(query, availableBuildings);
        setSuggestion(label, buildingName == null ? null : "Did you mean " + buildingName);
    }

    private static void setSuggestion(Label label, String text) {
        boolean hasSuggestion = text != null && !text.isBlank();
        label.setText(hasSuggestion ? text : "");
        label.setVisible(hasSuggestion);
        label.setManaged(hasSuggestion);
    }

    static String suggestedBuildingName(String query, List<Building> buildings) {
        if (query == null || query.isBlank()) {
            return null;
        }
        String normalizedQuery = query.trim().toLowerCase(Locale.ROOT);
        int threshold = Math.max(1, Math.min(2, normalizedQuery.length() / 5));
        Building closest = null;
        int closestDistance = Integer.MAX_VALUE;
        for (Building building : buildings) {
            String name = building.buildingName().trim();
            String normalizedName = name.toLowerCase(Locale.ROOT);
            String normalizedId = building.buildingId().toLowerCase(Locale.ROOT);
            if (normalizedName.startsWith(normalizedQuery)
                    || normalizedId.startsWith(normalizedQuery)
                    || List.of(normalizedName.split("\\s+")).stream()
                            .anyMatch(word -> word.startsWith(normalizedQuery))) {
                return null;
            }
            int distance = editDistance(normalizedQuery, normalizedName);
            for (String word : normalizedName.split("\\s+")) {
                distance = Math.min(distance, editDistance(normalizedQuery, word));
                int minPrefixLength = Math.max(1, normalizedQuery.length() - threshold);
                int maxPrefixLength = Math.min(
                        word.length(), normalizedQuery.length() + threshold);
                for (int prefixLength = minPrefixLength;
                        prefixLength <= maxPrefixLength;
                        prefixLength++) {
                    distance = Math.min(
                            distance,
                            editDistance(normalizedQuery, word.substring(0, prefixLength)));
                }
            }
            if (distance < closestDistance) {
                closest = building;
                closestDistance = distance;
            }
        }
        return closest != null && closestDistance <= threshold
                ? closest.buildingName()
                : null;
    }

    private static int editDistance(String first, String second) {
        int[] previous = new int[second.length() + 1];
        for (int j = 0; j <= second.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= first.length(); i++) {
            int[] current = new int[second.length() + 1];
            current[0] = i;
            for (int j = 1; j <= second.length(); j++) {
                int substitutionCost = first.charAt(i - 1) == second.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(
                        Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + substitutionCost);
            }
            previous = current;
        }
        return previous[second.length()];
    }

    private void filterDropdownItems(ComboBox<Building> dropdown, String text) {
        String query = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        Object currentValue = dropdown.getValue();
        boolean hasExplicitSelection = currentValue instanceof Building;
        dropdown.getItems().setAll(availableBuildings.stream()
                .filter(building -> query.isEmpty()
                        || building.buildingName().toLowerCase(Locale.ROOT).startsWith(query)
                        || building.buildingId().toLowerCase(Locale.ROOT).startsWith(query))
                .toList());
        if (!hasExplicitSelection) {
            // Replacing ComboBox items can implicitly select the first row.
            // Searching/opening the popup must not choose a route endpoint.
            dropdown.getSelectionModel().clearSelection();
            dropdown.setValue(null);
        }
    }

    private static void commitEditorSelection(ComboBox<Building> dropdown) {
        if (dropdown.getValue() != null) {
            return;
        }
        String query = dropdown.getEditor().getText() == null
                ? "" : dropdown.getEditor().getText().trim();
        if (query.isEmpty()) {
            return;
        }
        dropdown.getItems().stream()
                .filter(building -> building.buildingId().equalsIgnoreCase(query)
                        || building.buildingName().equalsIgnoreCase(query))
                .findFirst()
                .ifPresent(dropdown::setValue);
    }

    private static String rootMessage(Throwable exception) {
        Throwable cause = exception;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause.getMessage() == null ? cause.toString() : cause.getMessage();
    }

    private void onMapNodeClicked(MapNode node) {
        Building selected = new Building(node.id(), buildingNames.getOrDefault(node.id(), node.name()));
        if (selectedStartId == null || selectedDestinationId != null) {
            if (currentLocation.getItems().stream()
                    .anyMatch(building -> building.buildingId().equals(node.id()))) {
                selectBuilding(currentLocation, selected);
            } else {
                currentLocation.setValue(null);
                selectedStartId = node.id();
            }
            clearBuilding(destination);
            selectedDestinationId = null;
            map.clearSelection();
            map.setStartNode(node);
            routeResult.setText("Current location: " + selected.buildingName()
                    + ". Select a destination.");
            return;
        }

        if (destination.getItems().stream()
                .anyMatch(building -> building.buildingId().equals(node.id()))) {
            selectBuilding(destination, selected);
        } else {
            destination.setValue(null);
            selectedDestinationId = node.id();
        }
        onFindRoute();
    }

    private static void selectBuilding(ComboBox<Building> dropdown, Building building) {
        dropdown.getSelectionModel().select(building);
        dropdown.setValue(building);
        dropdown.getEditor().setText(building.buildingName());
    }

    private static void clearBuilding(ComboBox<Building> dropdown) {
        dropdown.getSelectionModel().clearSelection();
        dropdown.setValue(null);
        dropdown.getEditor().clear();
    }

    @FXML
    private void onFindRoute() {
        Building start = resolveBuildingInput(currentLocation);
        Building end = resolveBuildingInput(destination);
        String startId = start != null ? start.buildingId() : selectedStartId;
        String endId = end != null ? end.buildingId() : selectedDestinationId;
        if (startId == null || endId == null) {
            routeResult.setText("Select both a current building and a destination.");
            return;
        }
        if (map == null) {
            routeResult.setText("Map is still loading. Please try again in a moment.");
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
        } catch (RuntimeException exception) {
            map.setRoute(List.of());
            routeResult.setText("Unable to find route: " + rootMessage(exception));
        }
    }

    /**
     * Editable ComboBox values come from user text, so normalize the value
     * before routing instead of assuming JavaFX always supplied a Building.
     */
    private static Building selectedBuilding(ComboBox<Building> dropdown) {
        Object value = dropdown.getValue();
        if (value instanceof Building building) {
            return building;
        }
        if (value instanceof String text && !text.isBlank()) {
            return dropdown.getItems().stream()
                    .filter(building -> building.buildingId().equalsIgnoreCase(text.trim())
                            || building.buildingName().equalsIgnoreCase(text.trim()))
                    .findFirst()
                    .orElse(null);
        }
        return null;
    }

    /** Resolves both committed ComboBox values and text typed in the editor. */
    private Building resolveBuildingInput(ComboBox<Building> dropdown) {
        Building selected = selectedBuilding(dropdown);
        if (selected != null) {
            return selected;
        }

        String text = dropdown.getEditor().getText();
        if (text == null || text.isBlank()) {
            return null;
        }
        String input = text.trim();
        return availableBuildings.stream()
                .filter(building -> building.buildingId().equalsIgnoreCase(input)
                        || building.buildingName().equalsIgnoreCase(input))
                .findFirst()
                .orElse(null);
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
