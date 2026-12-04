package com.dion.SmartCampusNavigation.controller;

import com.dion.SmartCampusNavigation.MapCanvas;
import com.dion.SmartCampusNavigation.MapLoader;
import com.dion.SmartCampusNavigation.MapNode;
import com.dion.SmartCampusNavigation.algorithms.Dijkstra;
import com.dion.SmartCampusNavigation.algorithms.Greedy;
import com.dion.SmartCampusNavigation.algorithms.Search;
import com.dion.SmartCampusNavigation.data.CampusDataLoader;
import com.dion.SmartCampusNavigation.model.Building;
import com.dion.SmartCampusNavigation.model.CampusNode;
import com.dion.SmartCampusNavigation.services.RouteSelectionState;
import com.dion.SmartCampusNavigation.services.RouteServices;
import javafx.event.ActionEvent;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.util.StringConverter;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class DashboardController {
    @FXML private StackPane mapContainer;
    @FXML private Label connectionStatus;
    @FXML private ComboBox<Building> currentLocation;
    @FXML private ComboBox<Building> destination;
    @FXML private Label currentLocationError;
    @FXML private Label destinationError;
    @FXML private ToggleButton walkingModeButton;
    @FXML private ToggleButton vehicleModeButton;
    @FXML private Button findRoute;
    @FXML private Button fastRoute;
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
    private void onAlgorithm(ActionEvent event) throws IOException {
        syncRouteSelectionState();
        navigate(event, "/fxml/algorithms.fxml");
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
        configureSearchableDropdown(currentLocation, "Search current building...", currentLocationError);
        configureSearchableDropdown(destination, "Search destination...", destinationError);
        currentLocation.valueProperty().addListener((observable, oldValue, newValue) -> {
            selectedStartId = newValue == null ? null : newValue.buildingId();
            if (newValue != null) {
                RouteSelectionState.setStart(newValue.buildingId(), newValue.buildingName());
            }
        });
        destination.valueProperty().addListener((observable, oldValue, newValue) -> {
            selectedDestinationId = newValue == null ? null : newValue.buildingId();
            if (newValue != null) {
                RouteSelectionState.setDestination(newValue.buildingId(), newValue.buildingName());
            }
        });
        findRoute.setDisable(!connected);
        fastRoute.setDisable(!connected);
        configureTravelModeButtons(connected);

        Map<String, String> names = new HashMap<>(buildingNames);
        routeOptions.forEach(building -> names.put(building.buildingId(), building.buildingName()));
        buildingNames = Map.copyOf(names);
        restorePreviousRouteSelection(connected);
    }

    private void configureTravelModeButtons(boolean connected) {
        ToggleGroup modeGroup = new ToggleGroup();
        walkingModeButton.setToggleGroup(modeGroup);
        vehicleModeButton.setToggleGroup(modeGroup);
        walkingModeButton.setDisable(!connected);
        vehicleModeButton.setDisable(!connected);
        walkingModeButton.setSelected(RouteSelectionState.getMode() != Dijkstra.Mode.VEHICLE);
        vehicleModeButton.setSelected(RouteSelectionState.getMode() == Dijkstra.Mode.VEHICLE);
        modeGroup.selectedToggleProperty().addListener((observable, previous, selected) -> {
            if (selected == null) {
                modeGroup.selectToggle(previous == null ? walkingModeButton : previous);
                return;
            }
            RouteSelectionState.setMode(selectedMode());
            if (connected && selectedStartId != null && selectedDestinationId != null) {
                onFindRoute();
            }
        });
    }

    private Dijkstra.Mode selectedMode() {
        return vehicleModeButton != null && vehicleModeButton.isSelected()
                ? Dijkstra.Mode.VEHICLE
                : Dijkstra.Mode.WALKING;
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
            ComboBox<Building> dropdown, String prompt, Label validationMessage) {
        boolean[] updatingEditor = {false};
        String[] lastEditorText = {""};
        FilteredList<Building> filteredItems = new FilteredList<>(
                FXCollections.observableArrayList(availableBuildings));
        dropdown.setItems(filteredItems);
        dropdown.setCellFactory(list -> createBuildingCell(building -> {
            updatingEditor[0] = true;
            try {
                selectBuilding(dropdown, building);
                lastEditorText[0] = building.buildingName();
            } finally {
                updatingEditor[0] = false;
            }
            updateInputSuggestion(dropdown, validationMessage);
            dropdown.hide();
        }));
        validationMessage.setVisible(false);
        validationMessage.setManaged(false);
        dropdown.setEditable(true);
        dropdown.setFocusTraversable(true);
        dropdown.setPromptText(prompt);
        dropdown.getEditor().setPromptText(prompt);
        dropdown.getEditor().setEditable(true);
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
            updatingEditor[0] = true;
            try {
                lastEditorText[0] = newValue.buildingName();
                dropdown.getEditor().setText(newValue.buildingName());
            } finally {
                updatingEditor[0] = false;
            }
            updateInputSuggestion(dropdown, validationMessage);
        });

        dropdown.getEditor().textProperty().addListener((observable, oldText, newText) -> {
            if (updatingEditor[0]) {
                return;
            }
            String query = newText == null ? "" : newText.trim().toLowerCase(Locale.ROOT);
            lastEditorText[0] = newText == null ? "" : newText;
            Building selected = selectedBuilding(dropdown);
            if (selected != null
                    && !selected.buildingName().equalsIgnoreCase(query)) {
                dropdown.setValue(null);
            }
            filterDropdownItems(filteredItems, query);
            updateInputSuggestion(dropdown, validationMessage);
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
        dropdown.setOnShowing(event -> filterDropdownItems(filteredItems,
                dropdown.getValue() instanceof Building ? "" : dropdown.getEditor().getText()));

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

        dropdown.setOnHidden(event -> {
            updatingEditor[0] = true;
            try {
                Object value = dropdown.getValue();
                if (value instanceof Building building) {
                    lastEditorText[0] = building.buildingName();
                }
                dropdown.getEditor().setText(lastEditorText[0]);
                filteredItems.setPredicate(building -> true);
            } finally {
                updatingEditor[0] = false;
            }
        });
    }

    private void filterDropdownItems(FilteredList<Building> filteredItems, String text) {
        String query = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        filteredItems.setPredicate(building ->
                query.isEmpty()
                        || building.buildingName().toLowerCase(Locale.ROOT).startsWith(query)
                        || building.buildingId().toLowerCase(Locale.ROOT).startsWith(query));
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
            RouteSelectionState.setStart(node.id(), selected.buildingName());
            RouteSelectionState.clearDestination();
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
        RouteSelectionState.setDestination(node.id(), selected.buildingName());
        onFindRoute();
    }

    private void syncRouteSelectionState() {
        Building start = resolveBuildingInput(currentLocation);
        Building end = resolveBuildingInput(destination);
        String startId = start != null ? start.buildingId() : selectedStartId;
        String endId = end != null ? end.buildingId() : selectedDestinationId;
        String startName = start != null
                ? start.buildingName()
                : (startId == null ? null : buildingNames.getOrDefault(startId, startId));
        String endName = end != null
                ? end.buildingName()
                : (endId == null ? null : buildingNames.getOrDefault(endId, endId));
        RouteSelectionState.setRoute(startId, startName, endId, endName);
        RouteSelectionState.setMode(selectedMode());
    }

    private void restorePreviousRouteSelection(boolean connected) {
        boolean isVehicle = RouteSelectionState.getMode() == Dijkstra.Mode.VEHICLE;
        walkingModeButton.setSelected(!isVehicle);
        vehicleModeButton.setSelected(isVehicle);
        String savedStartId = RouteSelectionState.getStartNodeId();
        String savedDestId = RouteSelectionState.getDestinationNodeId();
        if (savedStartId != null) {
            Building startBuilding = findOptionById(savedStartId);
            if (startBuilding != null) {
                selectBuilding(currentLocation, startBuilding);
            }
            selectedStartId = savedStartId;
        }
        if (savedDestId != null) {
            Building destBuilding = findOptionById(savedDestId);
            if (destBuilding != null) {
                selectBuilding(destination, destBuilding);
            }
            selectedDestinationId = savedDestId;
        }
        if (connected && savedStartId != null && savedDestId != null) {
            onFindRoute();
        }
    }

    private Building findOptionById(String nodeId) {
        return availableBuildings.stream()
                .filter(building -> building.buildingId().equals(nodeId))
                .findFirst()
                .orElse(null);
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
        updateInputSuggestion(currentLocation, currentLocationError);
        updateInputSuggestion(destination, destinationError);
        Building start = resolveBuildingInput(currentLocation);
        Building end = resolveBuildingInput(destination);
        String startId = start != null ? start.buildingId() : selectedStartId;
        String endId = end != null ? end.buildingId() : selectedDestinationId;
        RouteSelectionState.setRoute(
                startId,
                startId == null ? null : buildingNames.getOrDefault(startId, startId),
                endId,
                endId == null ? null : buildingNames.getOrDefault(endId, endId));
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
            Dijkstra.Mode mode = selectedMode();
            RouteSelectionState.setMode(mode);
            Dijkstra.Path route = routeServices.findGraphRoute(
                    startId, endId, mode);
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
            String modeLabel = mode == Dijkstra.Mode.VEHICLE ? "Vehicle" : "Walking";
            routeResult.setText("From: " + startName + "\n"
                    + "To: " + destinationName + "\n"
                    + "Mode: " + modeLabel + "\n"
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

    @FXML
    private void onFindFastRoute() {
        updateInputSuggestion(currentLocation, currentLocationError);
        updateInputSuggestion(destination, destinationError);
        Building start = resolveBuildingInput(currentLocation);
        Building end = resolveBuildingInput(destination);
        String startId = start != null ? start.buildingId() : selectedStartId;
        String endId = end != null ? end.buildingId() : selectedDestinationId;
        RouteSelectionState.setRoute(
                startId,
                startId == null ? null : buildingNames.getOrDefault(startId, startId),
                endId,
                endId == null ? null : buildingNames.getOrDefault(endId, endId));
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
            // The greedy algorithm ignores walking/vehicle mode and uses raw
            // real-world distance, so the result is the fastest path either way.
            Greedy.Path route = routeServices.findFastRoute(startId, endId);
            if (!route.isReachable()) {
                map.setRoute(List.of());
                routeResult.setText("No fast route found between those buildings.");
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
                    + "Mode: Fast (greedy, ignores walking/vehicle)\n"
                    + "Distance: " + String.format(java.util.Locale.ROOT, "%.1f m",
                    route.realDistanceMeters()) + "\n"
                    + "Route: " + pathText);
        } catch (SQLException exception) {
            map.setRoute(List.of());
            routeResult.setText("Unable to find fast route: " + exception.getMessage());
        } catch (RuntimeException exception) {
            map.setRoute(List.of());
            routeResult.setText("Unable to find fast route: " + rootMessage(exception));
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

    private void updateInputSuggestion(ComboBox<Building> dropdown, Label validationMessage) {
        String input = dropdown.getEditor().getText();
        if (input == null || input.isBlank() || resolveBuildingInput(dropdown) != null) {
            validationMessage.setText("");
            validationMessage.setVisible(false);
            validationMessage.setManaged(false);
            return;
        }

        List<String> candidates = new ArrayList<>();
        for (Building building : availableBuildings) {
            candidates.add(building.buildingName());
            candidates.add(building.buildingId());
        }
        String suggestion = Search.suggestLocation(input, candidates);
        validationMessage.setText(suggestion == null
                ? "Location not found."
                : "Location not found. Did you mean " + suggestion + "?");
        validationMessage.setVisible(true);
        validationMessage.setManaged(true);
    }

    private static ListCell<Building> createBuildingCell() {
        return createBuildingCell(null);
    }

    private static ListCell<Building> createBuildingCell(Consumer<Building> onClick) {
        return new ListCell<>() {
            {
                if (onClick != null) {
                    addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
                        if (!isEmpty() && event.getButton() == MouseButton.PRIMARY) {
                            onClick.accept(getItem());
                            event.consume();
                        }
                    });
                }
            }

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
