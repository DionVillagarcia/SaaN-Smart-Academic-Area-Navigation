package com.dion.SmartCampusNavigation;

import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The 2D map. Data lives in WORLD coordinates; the "camera" (scale, offsetX, offsetY)
 * converts them to SCREEN pixels at draw time:
 *
 *     screenX = worldX * scale + offsetX
 *     screenY = worldY * scale + offsetY
 *
 * Pan changes the offsets, zoom changes scale (and the offsets, to zoom around the cursor).
 */
public class MapCanvas extends Canvas {

    // ---- Tunables ----
    private static final double MIN_SCALE = 0.2;
    private static final double MAX_SCALE = 8.0;
    private static final double PICK_RADIUS_PX = 14;      // click tolerance for selecting a node
    private static final double ROAD_WORLD_WIDTH = 8;     // road thickness in world units
    private static final double FIT_PADDING_PX = 40;

    // ---- Colors ----
    private static final Color BACKGROUND = Color.web("#eef1ea");
    private static final Color BUILDING_FILL = Color.web("#d8d2c4");
    private static final Color BUILDING_STROKE = Color.web("#b5ad9b");
    private static final Color ROAD_OUTLINE = Color.web("#c9c9c9");
    private static final Color ROAD_FILL = Color.WHITE;
    private static final Color ROUTE_OUTLINE = Color.web("#1a56c4");
    private static final Color ROUTE_FILL = Color.web("#3d8bff");
    private static final Color START_COLOR = Color.web("#2e9e4f");
    private static final Color END_COLOR = Color.web("#d93636");
    private static final Color SELECT_COLOR = Color.web("#f59e0b");

    // ---- Map data ----
    private List<MapNode> nodes = new ArrayList<>();
    private List<Road> roads = new ArrayList<>();
    private List<Building> buildings = new ArrayList<>();
    private List<MapNode> route = List.of();
    private MapNode startNode;
    private MapNode endNode;

    // ---- Camera ----
    private double scale = 1.0;
    private double offsetX = 0;
    private double offsetY = 0;
    private boolean fittedOnce = false;

    // ---- Mouse state ----
    private double lastMouseX;
    private double lastMouseY;

    /** Called when the user clicks a node. Wire this to your sidebar / controller. */
    private Consumer<MapNode> onNodeClicked = n -> { };

    public MapCanvas() {
        // Redraw whenever the canvas is resized.
        widthProperty().addListener((obs, o, n) -> redraw());
        heightProperty().addListener((obs, o, n) -> redraw());

        setOnMousePressed(this::handlePressed);
        setOnMouseDragged(this::handleDragged);
        setOnMouseReleased(e -> setCursor(Cursor.DEFAULT));
        setOnMouseClicked(this::handleClicked);
        setOnScroll(e -> {
            double factor = e.getDeltaY() > 0 ? 1.1 : 1 / 1.1;
            zoomAround(e.getX(), e.getY(), factor);
        });
    }

    // =====================================================================
    // Make the Canvas resizable so a StackPane/BorderPane can size it for us
    // (a plain Canvas never resizes by itself).
    // =====================================================================
    @Override public boolean isResizable() { return true; }
    @Override public double prefWidth(double height) { return 0; }
    @Override public double prefHeight(double width) { return 0; }
    @Override public double minWidth(double height)  { return 0; }
    @Override public double minHeight(double width)  { return 0; }
    @Override public double maxWidth(double height)  { return Double.MAX_VALUE; }
    @Override public double maxHeight(double width)  { return Double.MAX_VALUE; }
    @Override public void resize(double width, double height) {
        setWidth(width);
        setHeight(height);
    }

    // =====================================================================
    // Public API (what your controller / the backend calls)
    // =====================================================================
    public void setMapData(List<MapNode> nodes, List<Road> roads, List<Building> buildings) {
        this.nodes = nodes;
        this.roads = roads;
        this.buildings = buildings;
        this.fittedOnce = false;
        redraw();
    }

    public void setRoute(List<MapNode> route) {
        this.route = route == null ? List.of() : route;
        redraw();
    }

    public void setStartNode(MapNode n) { this.startNode = n; redraw(); }
    public void setEndNode(MapNode n)   { this.endNode = n;   redraw(); }

    public void setOnNodeClicked(Consumer<MapNode> handler) { this.onNodeClicked = handler; }

    /** Clears start, end and route (does not touch the camera). */
    public void clearSelection() {
        startNode = null;
        endNode = null;
        route = List.of();
        redraw();
    }

    /** Fits the whole map into the window. Use this for your "Reset view" button. */
    public void resetView() {
        fitToContent();
        redraw();
    }

    /** Smoothly-enough centers on a node, e.g. after the user picks a search result. */
    public void focusOn(MapNode n) {
        offsetX = getWidth() / 2 - n.x() * scale;
        offsetY = getHeight() / 2 - n.y() * scale;
        redraw();
    }

    public void zoomIn()  { zoomAround(getWidth() / 2, getHeight() / 2, 1.25); }
    public void zoomOut() { zoomAround(getWidth() / 2, getHeight() / 2, 1 / 1.25); }

    // =====================================================================
    // Coordinate conversion
    // =====================================================================
    private double toScreenX(double wx) { return wx * scale + offsetX; }
    private double toScreenY(double wy) { return wy * scale + offsetY; }
    private double toWorldX(double sx)  { return (sx - offsetX) / scale; }
    private double toWorldY(double sy)  { return (sy - offsetY) / scale; }

    // =====================================================================
    // Input handling
    // =====================================================================
    private void handlePressed(MouseEvent e) {
        lastMouseX = e.getX();
        lastMouseY = e.getY();
    }

    private void handleDragged(MouseEvent e) {
        setCursor(Cursor.CLOSED_HAND);
        offsetX += e.getX() - lastMouseX;
        offsetY += e.getY() - lastMouseY;
        lastMouseX = e.getX();
        lastMouseY = e.getY();
        redraw();
    }

    private void handleClicked(MouseEvent e) {
        // A drag also fires "clicked" on release; ignore it so panning doesn't select things.
        if (!e.isStillSincePress()) {
            return;
        }
        MapNode hit = nodeAt(e.getX(), e.getY());
        if (hit != null) {
            onNodeClicked.accept(hit);
        }
    }

    /**
     * Zoom while keeping the world point under (px, py) fixed on screen.
     * This is the "zoom around cursor" trick.
     */
    private void zoomAround(double px, double py, double factor) {
        double newScale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale * factor));
        double k = newScale / scale;
        offsetX = px - (px - offsetX) * k;
        offsetY = py - (py - offsetY) * k;
        scale = newScale;
        redraw();
    }

    private MapNode nodeAt(double sx, double sy) {
        MapNode best = null;
        double bestDist = PICK_RADIUS_PX;
        for (MapNode n : nodes) {
            double d = Math.hypot(toScreenX(n.x()) - sx, toScreenY(n.y()) - sy);
            if (d <= bestDist) {
                bestDist = d;
                best = n;
            }
        }
        return best;
    }

    // =====================================================================
    // Camera fitting
    // =====================================================================
    private void fitToContent() {
        if (nodes.isEmpty() || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (MapNode n : nodes) {
            minX = Math.min(minX, n.x()); maxX = Math.max(maxX, n.x());
            minY = Math.min(minY, n.y()); maxY = Math.max(maxY, n.y());
        }
        for (Building b : buildings) {
            for (double[] c : b.corners()) {
                minX = Math.min(minX, c[0]); maxX = Math.max(maxX, c[0]);
                minY = Math.min(minY, c[1]); maxY = Math.max(maxY, c[1]);
            }
        }
        double contentW = Math.max(1, maxX - minX);
        double contentH = Math.max(1, maxY - minY);
        double availW = Math.max(1, getWidth() - 2 * FIT_PADDING_PX);
        double availH = Math.max(1, getHeight() - 2 * FIT_PADDING_PX);

        scale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, Math.min(availW / contentW, availH / contentH)));
        offsetX = (getWidth() - contentW * scale) / 2 - minX * scale;
        offsetY = (getHeight() - contentH * scale) / 2 - minY * scale;
        fittedOnce = true;
    }

    // =====================================================================
    // Drawing: one method, fixed layer order, called whenever anything changes
    // =====================================================================
    public void redraw() {
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (!fittedOnce) {
            fitToContent(); // first draw: show the whole map
        }

        GraphicsContext gc = getGraphicsContext2D();

        // 1. Background
        gc.setFill(BACKGROUND);
        gc.fillRect(0, 0, w, h);

        // 2. Roads first, so buildings sit on top and hide the part inside them
        double roadWidth = clamp(ROAD_WORLD_WIDTH * scale, 3, 28);
        gc.setLineCap(StrokeLineCap.ROUND);
        gc.setLineJoin(StrokeLineJoin.ROUND);
        drawRoads(gc, ROAD_OUTLINE, roadWidth + 3);
        drawRoads(gc, ROAD_FILL, roadWidth);

        // 3. Buildings
        drawBuildings(gc);

        // 4. Route highlight (stays after buildings so it is visible on top)
        drawRoute(gc, roadWidth);

        // 2. Buildings
        drawBuildings(gc);

        
        // 4. Route highlight (on top of the roads)
        drawRoute(gc, roadWidth);

        // 5. Node dots + labels
        drawNodes(gc);

        // 6. Markers last so nothing covers them
        drawMarker(gc, startNode, START_COLOR);
        drawMarker(gc, endNode, END_COLOR);
    }

    private void drawBuildings(GraphicsContext gc) {
        gc.setLineWidth(1.5);
        for (Building b : buildings) {
            int n = b.corners().size();
            double[] xs = new double[n];
            double[] ys = new double[n];
            for (int i = 0; i < n; i++) {
                xs[i] = toScreenX(b.corners().get(i)[0]);
                ys[i] = toScreenY(b.corners().get(i)[1]);
            }
            gc.setFill(BUILDING_FILL);
            gc.fillPolygon(xs, ys, n);
            gc.setStroke(BUILDING_STROKE);
            gc.strokePolygon(xs, ys, n);
        }
    }

    private void drawRoads(GraphicsContext gc, Color color, double width) {
    gc.setStroke(color);
    gc.setLineWidth(width);
    for (Road r : roads) {
    List<double[]> p = r.points(buildings);
        for (int i = 1; i < p.size(); i++) {
            gc.strokeLine(toScreenX(p.get(i - 1)[0]), toScreenY(p.get(i - 1)[1]),
                        toScreenX(p.get(i)[0]),     toScreenY(p.get(i)[1]));
        }
    }
}

    private void drawRoute(GraphicsContext gc, double roadWidth) {
        if (route.size() < 2) {
            return;
        }
        List<double[]> pts = new ArrayList<>();
        for (int i = 1; i < route.size(); i++) {
            List<double[]> seg = Road.shapePoints(route.get(i - 1), route.get(i), buildings);
            pts.addAll(i == 1 ? seg : seg.subList(1, seg.size()));
        }
        double[] xs = new double[pts.size()];
        double[] ys = new double[pts.size()];
        for (int i = 0; i < pts.size(); i++) {
            xs[i] = toScreenX(pts.get(i)[0]);
            ys[i] = toScreenY(pts.get(i)[1]);
        }
        gc.setStroke(ROUTE_OUTLINE);
        gc.setLineWidth(roadWidth + 4);
        gc.strokePolyline(xs, ys, xs.length);
        gc.setStroke(ROUTE_FILL);
        gc.setLineWidth(roadWidth);
        gc.strokePolyline(xs, ys, xs.length);
    }

    private void drawNodes(GraphicsContext gc) {
        gc.setFont(Font.font("System", 12));
        gc.setTextAlign(TextAlignment.CENTER);
        boolean showLabels = scale >= 0.6; // hide labels when zoomed far out to avoid clutter
        for (MapNode n : nodes) {
            double sx = toScreenX(n.x());
            double sy = toScreenY(n.y());
            gc.setFill(Color.web("#555555"));
            gc.fillOval(sx - 3.5, sy - 3.5, 7, 7);
            if (showLabels) {
                drawLabel(gc, n.name(), sx, sy - 12);
            }
        }
    }

    /** Text with a white halo so it stays readable over roads and buildings. */
    private void drawLabel(GraphicsContext gc, String text, double x, double y) {
        gc.setStroke(Color.color(1, 1, 1, 0.9));
        gc.setLineWidth(3);
        gc.strokeText(text, x, y);
        gc.setFill(Color.web("#222222"));
        gc.fillText(text, x, y);
    }

    private void drawMarker(GraphicsContext gc, MapNode n, Color color) {
        if (n == null) {
            return;
        }
        double sx = toScreenX(n.x());
        double sy = toScreenY(n.y());
        gc.setFill(color);
        gc.fillOval(sx - 9, sy - 9, 18, 18);
        gc.setStroke(Color.WHITE);
        gc.setLineWidth(3);
        gc.strokeOval(sx - 9, sy - 9, 18, 18);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
