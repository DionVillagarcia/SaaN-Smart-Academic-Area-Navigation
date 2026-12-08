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
import com.dion.SmartCampusNavigation.model.Location;
import com.dion.SmartCampusNavigation.model.LocationDirectoryEntry;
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
    private record RouteOption(
            String optionId,
            String routeNodeId,
            String label,
            LocationDirectoryEntry location,
            List<String> aliases) {
    }

    @FXML private StackPane mapContainer;
    @FXML private Label connectionStatus;
    @FXML private ComboBox<RouteOption> currentLocation;
    @FXML private ComboBox<RouteOption> destination;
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
    private List<RouteOption> availableRouteOptions = List.of();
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
        List<LocationDirectoryEntry> locations = List.of();
        boolean connected = false;

        try {
            dataLoader.initializeAndLoad();
            connected = routeServices.testConnection();
            if (connected) {
                buildings = routeServices.listBuildings();
                nodes = routeServices.listNodes();
                locations = routeServices.listLocations();
            }
            connectionStatus.setText(connected
                    ? "Connected to SQLite; campus CSV data loaded."
                    : "SQLite connection check failed.");
        } catch (SQLException | IOException exception) {
            connectionStatus.setText("SQLite connection failed: " + exception.getMessage());
        }
        // The route graph is defined by nodes.csv, so expose every graph node
        // in both selectors instead of limiting the controls to building.csv.
        List<Building> graphOptions = (mapLoader == null ? nodes.stream()
                .map(node -> new Building(node.nodeId(), node.nodeName()))
                .toList()
                : mapLoader.nodes.stream()
                .map(node -> new Building(node.id(), node.name()))
                .toList());
        if (graphOptions.isEmpty()) {
            graphOptions = nodes.stream()
                .map(node -> new Building(node.nodeId(), node.nodeName()))
                .toList();
        }
        if (graphOptions.isEmpty()) {
            graphOptions = buildings;
        }
        buildingNames = graphOptions.stream().collect(
                Collectors.toMap(Building::buildingId, Building::buildingName, (first, second) -> first));
        List<RouteOption> routeOptions = new ArrayList<>();
        for (Building building : graphOptions) {
            routeOptions.add(new RouteOption(
                    building.buildingId(),
                    building.buildingId(),
                    building.buildingName(),
                    null,
                    List.of()));
        }
        for (LocationDirectoryEntry entry : locations) {
            Location location = entry.location();
            routeOptions.add(new RouteOption(
                    location.locationId(),
                    location.buildingId(),
                    formatLocationOption(entry),
                    entry,
                    locationAliases(location)));
        }
        availableRouteOptions = List.copyOf(routeOptions);
        currentLocation.getItems().setAll(availableRouteOptions);
        destination.getItems().setAll(availableRouteOptions);
        currentLocation.setCellFactory(list -> createRouteOptionCell());
        currentLocation.setButtonCell(createRouteOptionCell());
        destination.setCellFactory(list -> createRouteOptionCell());
        destination.setButtonCell(createRouteOptionCell());
        configureSearchableDropdown(
                currentLocation, "Search current building or location...", currentLocationError);
        configureSearchableDropdown(
                destination, "Search destination building or location...", destinationError);
        currentLocation.valueProperty().addListener((observable, oldValue, newValue) -> {
            selectedStartId = newValue == null ? null : newValue.routeNodeId();
            if (newValue != null) {
                RouteSelectionState.setStart(
                        newValue.routeNodeId(),
                        buildingNames.getOrDefault(newValue.routeNodeId(), newValue.routeNodeId()));
            }
        });
        destination.valueProperty().addListener((observable, oldValue, newValue) -> {
            selectedDestinationId = newValue == null ? null : newValue.routeNodeId();
            if (newValue != null) {
                RouteSelectionState.setDestination(
                        newValue.routeNodeId(),
                        buildingNames.getOrDefault(newValue.routeNodeId(), newValue.routeNodeId()));
            }
        });
        findRoute.setDisable(!connected);
        fastRoute.setDisable(!connected);
        configureTravelModeButtons(connected);

        Map<String, String> names = new HashMap<>(buildingNames);
        graphOptions.forEach(building -> names.put(building.buildingId(), building.buildingName()));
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
            ComboBox<RouteOption> dropdown, String prompt, Label validationMessage) {
        boolean[] updatingEditor = {false};
        String[] lastEditorText = {""};
        FilteredList<RouteOption> filteredItems = new FilteredList<>(
                FXCollections.observableArrayList(availableRouteOptions));
        dropdown.setItems(filteredItems);
        dropdown.setCellFactory(list -> createRouteOptionCell(option -> {
            updatingEditor[0] = true;
            try {
                selectRouteOption(dropdown, option);
                lastEditorText[0] = option.label();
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
            public String toString(RouteOption option) {
                return option == null ? "" : option.label();
            }

            @Override
            public RouteOption fromString(String text) {
                if (text == null || text.isBlank()) {
                    return null;
                }
                return availableRouteOptions.stream()
                        .filter(option -> option.optionId().equalsIgnoreCase(text.trim())
                                || option.label().equalsIgnoreCase(text.trim())
                                || option.aliases().stream()
                                        .anyMatch(alias -> alias.equalsIgnoreCase(text.trim())))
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
                lastEditorText[0] = newValue.label();
                dropdown.getEditor().setText(newValue.label());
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
            RouteOption selected = selectedRouteOption(dropdown);
            if (selected != null
                    && !selected.label().equalsIgnoreCase(query)) {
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
                dropdown.getValue() instanceof RouteOption ? "" : dropdown.getEditor().getText()));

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
                if (value instanceof RouteOption option) {
                    lastEditorText[0] = option.label();
                }
                dropdown.getEditor().setText(lastEditorText[0]);
                filteredItems.setPredicate(option -> true);
            } finally {
                updatingEditor[0] = false;
            }
        });
    }

    private void filterDropdownItems(FilteredList<RouteOption> filteredItems, String text) {
        String query = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        filteredItems.setPredicate(option ->
                query.isEmpty()
                        || option.label().toLowerCase(Locale.ROOT).contains(query)
                        || option.optionId().toLowerCase(Locale.ROOT).contains(query)
                        || option.aliases().stream()
                                .anyMatch(alias -> alias.toLowerCase(Locale.ROOT).contains(query)));
    }

    private static void commitEditorSelection(ComboBox<RouteOption> dropdown) {
        if (dropdown.getValue() != null) {
            return;
        }
        String query = dropdown.getEditor().getText() == null
                ? "" : dropdown.getEditor().getText().trim();
        if (query.isEmpty()) {
            return;
        }
        dropdown.getItems().stream()
                .filter(option -> option.optionId().equalsIgnoreCase(query)
                        || option.label().equalsIgnoreCase(query)
                        || option.aliases().stream().anyMatch(alias -> alias.equalsIgnoreCase(query)))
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
        RouteOption selected = findGraphOptionByNodeId(node.id());
        String selectedName = buildingNames.getOrDefault(node.id(), node.name());
        if (selectedStartId == null || selectedDestinationId != null) {
            if (selected != null) {
                selectRouteOption(currentLocation, selected);
            } else {
                currentLocation.setValue(null);
                selectedStartId = node.id();
            }
            clearRouteOption(destination);
            selectedDestinationId = null;
            RouteSelectionState.setStart(node.id(), selectedName);
            RouteSelectionState.clearDestination();
            map.clearSelection();
            map.setStartNode(node);
            routeResult.setText("Current location: " + selectedName
                    + ". Select a destination.");
            return;
        }

        if (selected != null) {
            selectRouteOption(destination, selected);
        } else {
            destination.setValue(null);
            selectedDestinationId = node.id();
        }
        RouteSelectionState.setDestination(node.id(), selectedName);
        onFindRoute();
    }

    private void syncRouteSelectionState() {
        RouteOption start = resolveRouteOption(currentLocation);
        RouteOption end = resolveRouteOption(destination);
        String startId = start != null ? start.routeNodeId() : selectedStartId;
        String endId = end != null ? end.routeNodeId() : selectedDestinationId;
        String startName = start != null
                ? buildingNames.getOrDefault(start.routeNodeId(), start.routeNodeId())
                : (startId == null ? null : buildingNames.getOrDefault(startId, startId));
        String endName = end != null
                ? buildingNames.getOrDefault(end.routeNodeId(), end.routeNodeId())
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
            RouteOption startOption = findGraphOptionByNodeId(savedStartId);
            if (startOption != null) {
                selectRouteOption(currentLocation, startOption);
            }
            selectedStartId = savedStartId;
        }
        if (savedDestId != null) {
            RouteOption destinationOption = findGraphOptionByNodeId(savedDestId);
            if (destinationOption != null) {
                selectRouteOption(destination, destinationOption);
            }
            selectedDestinationId = savedDestId;
        }
        if (connected && savedStartId != null && savedDestId != null) {
            onFindRoute();
        }
    }

    private RouteOption findGraphOptionByNodeId(String nodeId) {
        return availableRouteOptions.stream()
                .filter(option -> option.location() == null && option.routeNodeId().equals(nodeId))
                .findFirst()
                .orElse(null);
    }

    private static void selectRouteOption(ComboBox<RouteOption> dropdown, RouteOption option) {
        dropdown.getSelectionModel().select(option);
        dropdown.setValue(option);
        dropdown.getEditor().setText(option.label());
    }

    private static void clearRouteOption(ComboBox<RouteOption> dropdown) {
        dropdown.getSelectionModel().clearSelection();
        dropdown.setValue(null);
        dropdown.getEditor().clear();
    }

    @FXML
    private void onFindRoute() {
        findAndDisplayRoute(false);
    }

    @FXML
    private void onFindFastRoute() {
        findAndDisplayRoute(true);
    }

    private void findAndDisplayRoute(boolean greedyFast) {
        updateInputSuggestion(currentLocation, currentLocationError);
        updateInputSuggestion(destination, destinationError);
        RouteOption start = resolveRouteOption(currentLocation);
        RouteOption end = resolveRouteOption(destination);
        String startId = start != null ? start.routeNodeId() : selectedStartId;
        String endId = end != null ? end.routeNodeId() : selectedDestinationId;
        selectedStartId = startId;
        selectedDestinationId = endId;
        RouteSelectionState.setRoute(
                startId,
                startId == null ? null : buildingNames.getOrDefault(startId, startId),
                endId,
                endId == null ? null : buildingNames.getOrDefault(endId, endId));
        if (startId == null || endId == null) {
            routeResult.setText("Select both a current location and a destination.");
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
            List<String> routeNodeIds;
            double distanceMeters;
            String modeLabel;
            if (greedyFast) {
                Greedy.Path fast = routeServices.findFastRoute(startId, endId);
                if (!fast.isReachable()) {
                    map.setRoute(List.of());
                    routeResult.setText("No fast route found between those locations.");
                    return;
                }
                routeNodeIds = fast.nodeIds();
                distanceMeters = fast.realDistanceMeters();
                modeLabel = "Fast (greedy, ignores walking/vehicle)";
            } else {
                // The database graph is the routing source of truth. IDs selected
                // from the map can therefore be junctions as well as buildings.
                Dijkstra.Mode mode = selectedMode();
                RouteSelectionState.setMode(mode);
                Dijkstra.Path route = routeServices.findGraphRoute(startId, endId, mode);
                if (!route.isReachable()) {
                    map.setRoute(List.of());
                    routeResult.setText("No route found between those locations.");
                    return;
                }
                routeNodeIds = route.nodeIds();
                distanceMeters = route.realDistanceMeters();
                modeLabel = mode == Dijkstra.Mode.VEHICLE ? "Vehicle" : "Walking";
            }

            List<MapNode> mapRoute = new ArrayList<>();
            for (String nodeId : routeNodeIds) {
                MapNode node = mapNodes.get(nodeId);
                if (node == null) {
                    map.setRoute(List.of());
                    routeResult.setText("Map data is missing route node: " + nodeId);
                    return;
                }
                mapRoute.add(node);
            }
            map.setRoute(mapRoute);
            String pathText = routeNodeIds.stream()
                    .map(nodeId -> buildingNames.getOrDefault(nodeId, nodeId))
                    .collect(Collectors.joining(" -> "));
            String startName = start == null
                    ? buildingNames.getOrDefault(startId, startId)
                    : start.label();
            String destinationName = end == null
                    ? buildingNames.getOrDefault(endId, endId)
                    : end.label();
            routeResult.setText("From: " + startName + "\n"
                    + "To: " + destinationName + "\n"
                    + "Mode: " + modeLabel + "\n"
                    + "Distance: " + String.format(Locale.ROOT, "%.1f m", distanceMeters) + "\n"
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
     * before routing instead of assuming JavaFX always supplied a route option.
     */
    private static RouteOption selectedRouteOption(ComboBox<RouteOption> dropdown) {
        Object value = dropdown.getValue();
        if (value instanceof RouteOption option) {
            return option;
        }
        return null;
    }

    /** Resolves both committed ComboBox values and text typed in the editor. */
    private RouteOption resolveRouteOption(ComboBox<RouteOption> dropdown) {
        RouteOption selected = selectedRouteOption(dropdown);
        if (selected != null) {
            return selected;
        }

        String text = dropdown.getEditor().getText();
        if (text == null || text.isBlank()) {
            return null;
        }
        String input = text.trim();
        return availableRouteOptions.stream()
                .filter(option -> option.optionId().equalsIgnoreCase(input)
                        || option.label().equalsIgnoreCase(input)
                        || option.aliases().stream().anyMatch(alias -> alias.equalsIgnoreCase(input)))
                .findFirst()
                .orElse(null);
    }

    private void updateInputSuggestion(ComboBox<RouteOption> dropdown, Label validationMessage) {
        String input = dropdown.getEditor().getText();
        if (input == null || input.isBlank()
                || resolveRouteOption(dropdown) != null
                || availableRouteOptions.stream().anyMatch(option -> matchesSearch(option, input))) {
            validationMessage.setText("");
            validationMessage.setVisible(false);
            validationMessage.setManaged(false);
            return;
        }

        List<String> candidates = new ArrayList<>();
        for (RouteOption option : availableRouteOptions) {
            candidates.add(option.label());
            candidates.add(option.optionId());
            candidates.addAll(option.aliases());
        }
        String suggestion = Search.suggestLocation(input, candidates);
        validationMessage.setText(suggestion == null
                ? "Location not found."
                : "Location not found. Did you mean " + suggestion + "?");
        validationMessage.setVisible(true);
        validationMessage.setManaged(true);
    }

    private static ListCell<RouteOption> createRouteOptionCell() {
        return createRouteOptionCell(null);
    }

    private static ListCell<RouteOption> createRouteOptionCell(Consumer<RouteOption> onClick) {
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
            protected void updateItem(RouteOption option, boolean empty) {
                super.updateItem(option, empty);
                String text = empty || option == null ? null : option.label();
                setText(text);
                setTooltip(text == null ? null : new Tooltip(text));
            }
        };
    }

    private static String formatLocationOption(LocationDirectoryEntry entry) {
        return entry.location().locationName() + " — " + entry.buildingName()
                + formatLocationDetails(entry.location());
    }

    private static List<String> locationAliases(Location location) {
        return location.locationName().toLowerCase(Locale.ROOT).contains("registrar")
                ? List.of("Registration Office")
                : List.of();
    }

    private static boolean matchesSearch(RouteOption option, String query) {
        String normalized = query.trim().toLowerCase(Locale.ROOT);
        return option.label().toLowerCase(Locale.ROOT).contains(normalized)
                || option.optionId().toLowerCase(Locale.ROOT).contains(normalized)
                || option.aliases().stream()
                        .anyMatch(alias -> alias.toLowerCase(Locale.ROOT).contains(normalized));
    }

    private static String formatLocationDetails(Location location) {
        List<String> details = new ArrayList<>();
        if (location.floor() != null && !location.floor().isBlank()) {
            details.add(formatFloor(location.floor()));
        }
        if (location.room() != null && !location.room().isBlank()) {
            details.add("Room " + location.room());
        }
        return details.isEmpty() ? "" : " (" + String.join(", ", details) + ")";
    }

    private static String formatFloor(String floor) {
        try {
            int number = Integer.parseInt(floor);
            int lastTwoDigits = number % 100;
            String suffix = lastTwoDigits >= 11 && lastTwoDigits <= 13
                    ? "th"
                    : switch (number % 10) {
                        case 1 -> "st";
                        case 2 -> "nd";
                        case 3 -> "rd";
                        default -> "th";
                    };
            return number + suffix + " Floor";
        } catch (NumberFormatException exception) {
            return "Floor " + floor;
        }
    }
}
