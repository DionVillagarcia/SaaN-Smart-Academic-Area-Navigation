package com.dion.SmartCampusNavigation;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;

import java.util.List;

/**
 * Controller for main.fxml.
 * Every @FXML field name must match an fx:id set in Scene Builder (Code section of the Inspector).
 */
public class MainController {

    // ---- Injected from main.fxml ----
    @FXML private StackPane mapContainer;   // the empty StackPane in CENTER
    @FXML private Label lblCurrent;         // optional: remove if you don't have these labels
    @FXML private Label lblDestination;
    @FXML private Label lblDistance;

    // ---- Created in code ----
    private final MapCanvas map = new MapCanvas();
    private final MapLoader data = new MapLoader();

    private MapNode start;
    private MapNode end;

    /** JavaFX calls this automatically after the FXML is loaded and the @FXML fields are filled. */
    @FXML
    public void initialize() {
        map.setMapData(data.nodes, data.roads, data.buildings);
        map.setOnNodeClicked(this::onNodeClicked);

        // Index 0 = bottom layer, so the floating info panel (already in the StackPane) stays on top.
        mapContainer.getChildren().add(0, map);
    }

    // =====================================================================
    // Map interaction
    // =====================================================================
    private void onNodeClicked(MapNode node) {
        if (start == null || end != null) {          // first click, or starting a new trip
            start = node;
            end = null;
            map.clearSelection();
            map.setStartNode(start);
            setText(lblCurrent, "Current Location: " + start.name());
            setText(lblDestination, "Destination: -");
            setText(lblDistance, "Distance: -");
            return;
        }

        end = node;
        map.setEndNode(end);
        setText(lblDestination, "Destination: " + end.name());

        // Swap DemoRouter for the backend's Dijkstra when it's ready.
        List<MapNode> path = DemoRouter.shortestPath(data.roads, start, end);
        map.setRoute(path);

        if (path.isEmpty()) {
            setText(lblDistance, "Distance: no route found");
            return;
        }
        setText(lblDistance, "Distance: " + Math.round(routeMeters(path)) + " m");
    }

    /** Display only: adds up the pathways.csv weights (meters) along the route the router returned. */
    private double routeMeters(List<MapNode> path) {
        double total = 0;
        for (int i = 1; i < path.size(); i++) {
            String a = path.get(i - 1).id();
            String b = path.get(i).id();
            for (Road r : data.roads) {
                if ((r.from().id().equals(a) && r.to().id().equals(b))
                        || (r.from().id().equals(b) && r.to().id().equals(a))) {
                    total += r.distance();
                    break;
                }
            }
        }
        return total;
    }

    // =====================================================================
    // Handlers you can wire in Scene Builder (Code → On Action)
    // =====================================================================
    @FXML private void onZoomIn()    { map.zoomIn(); }
    @FXML private void onZoomOut()   { map.zoomOut(); }
    @FXML private void onResetView() { map.resetView(); }

    @FXML
    private void onClearRoute() {
        start = null;
        end = null;
        map.clearSelection();
        setText(lblCurrent, "Current Location: -");
        setText(lblDestination, "Destination: -");
        setText(lblDistance, "Distance: -");
    }

    /** Null-safe, so the app still runs if a label has no fx:id yet. */
    private static void setText(Label label, String text) {
        if (label != null) {
            label.setText(text);
        }
    }
}