package com.dion.SmartCampusNavigation;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.transform.Affine;
import javafx.util.Duration;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A node-and-edge picture of the campus graph, for showing how Dijkstra / BFS / DFS walk through it.
 *
 *   PATH nodes      small circles  (gate, P*, R*, J*, B*)             each one is its own node
 *   BUILDING nodes  big circles    (the parents)
 *   ROOM nodes      tiny circles   (the children, from the rooms csv) hidden until you expand their building
 *
 * Roads are lines with their distance (m). A room is joined to its building by a thin line.
 *
 * Use it from your algorithm screen:
 *
 *     GraphView graph = new GraphView(new MapLoader(), RoomData.load());
 *     container.getChildren().add(graph);                       // any resizable pane
 *     graph.setOnNodeClicked(id -> ...);                         // single click on a node
 *     graph.play(steps, 400);                                    // steps come from the algorithm
 *
 * A "step" is just (node id, state). The algorithm side only has to emit them in order, for example:
 *     FRONTIER when a node is discovered, CURRENT when it is being processed, VISITED when it is done,
 *     PATH for the final route (or call highlightPath(listOfIds)).
 *
 * Mouse: drag = pan, wheel = zoom, single click = select, double click on a building = show/hide its rooms.
 */
public class GraphView extends Pane {

    public enum Kind { PATH, BUILDING, ROOM }

    public enum State { UNVISITED, FRONTIER, CURRENT, VISITED, PATH }

    /** One frame of the animation: node `nodeId` becomes `state`. */
    public record Step(String nodeId, State state) { }

    // ---- Tunables ----
    private static final double SPACING = 1.6;          // spreads the map coordinates out so circles have room
    private static final double R_PATH = 12;
    private static final double R_BUILDING = 26;
    private static final double R_ROOM = 9;
    private static final double RING_FIRST = 56;        // distance of the first ring of rooms from the building
    private static final double RING_STEP = 30;         // extra distance per floor
    private static final double FIT_PADDING = 40;

    // ---- Colors ----
    private static final Color BACKGROUND = Color.web("#eef1ea");
    private static final Color EDGE = Color.web("#9aa3ad");
    private static final Color EDGE_PATH = Color.web("#2eaa5a");
    private static final Color WEIGHT = Color.web("#d93636");
    private static final Color TEXT = Color.web("#222222");

    private static final Color PATH_FILL = Color.web("#cfd8e3");
    private static final Color PATH_STROKE = Color.web("#5b6b7a");
    private static final Color BUILDING_FILL = Color.web("#e8d9b5");
    private static final Color BUILDING_STROKE = Color.web("#a8905a");
    private static final Color ROOM_FILL = Color.web("#cfe8d5");
    private static final Color ROOM_STROKE = Color.web("#4f8a63");

    private static final Color FRONTIER = Color.web("#ffe08a");
    private static final Color CURRENT = Color.web("#ff9d4d");
    private static final Color VISITED = Color.web("#9ec5ff");
    private static final Color ROUTE = Color.web("#7ddc9a");

    /** One node on screen. */
    private static final class GNode {
        final String id;
        final String name;
        final Kind kind;
        final double x;
        final double y;
        final Group group = new Group();
        final Circle circle;
        final List<GNode> children = new ArrayList<>();
        String label = "";          // rooms only: the short room code shown under the circle
        Line parentLine;            // rooms only: the line to the building
        Circle badge;               // buildings with rooms only
        boolean expanded;

        GNode(String id, String name, Kind kind, double x, double y, double radius) {
            this.id = id;
            this.name = name;
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.circle = new Circle(x, y, radius);
        }
    }

    private final Group world = new Group();
    private final Group edgeLayer = new Group();
    private final Group nodeLayer = new Group();

    private final Map<String, GNode> nodes = new LinkedHashMap<>();
    private final Map<String, Line> roadLines = new HashMap<>();   // "idA|idB" (sorted) -> line
    private final List<Road> roads;
    private Timeline timeline;

    // camera: screen = world * scale + (tx, ty)
    private final Affine camera = new Affine();
    private double scale = 1;
    private double tx = 0;
    private double ty = 0;
    private boolean fitted = false;
    private double lastX;
    private double lastY;

    private Consumer<String> onNodeClicked = id -> { };

    public GraphView(MapLoader data, List<RoomData.Room> rooms) {
        this.roads = data.roads;

        setStyle("-fx-background-color: #eef1ea;");
        world.getTransforms().add(camera);
        world.getChildren().addAll(edgeLayer, nodeLayer);
        getChildren().add(world);

        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);

        build(data, rooms);
        installCamera();

        widthProperty().addListener((o, a, b) -> fitOnce());
        heightProperty().addListener((o, a, b) -> fitOnce());
    }

    // =====================================================================
    // Public API
    // =====================================================================

    public void setOnNodeClicked(Consumer<String> handler) {
        this.onNodeClicked = handler;
    }

    /** Colors one node. */
    public void setState(String nodeId, State state) {
        GNode n = nodes.get(nodeId);
        if (n == null) {
            return;
        }
        n.circle.setFill(fillFor(n.kind, state));
        n.circle.setStrokeWidth(state == State.CURRENT ? 4 : 2);
        if (state == State.CURRENT) {
            n.group.toFront();
        }
    }

    /** Back to the starting look: every node plain, every road plain. */
    public void resetStates() {
        stop();
        for (GNode n : nodes.values()) {
            setState(n.id, State.UNVISITED);
        }
        for (Line l : roadLines.values()) {
            l.setStroke(EDGE);
            l.setStrokeWidth(2);
        }
    }

    /** Colors the final route: its nodes and the roads between them. */
    public void highlightPath(List<String> ids) {
        for (int i = 0; i < ids.size(); i++) {
            setState(ids.get(i), State.PATH);
            if (i > 0) {
                Line l = roadLines.get(key(ids.get(i - 1), ids.get(i)));
                if (l != null) {
                    l.setStroke(EDGE_PATH);
                    l.setStrokeWidth(5);
                }
            }
        }
    }

    /** Plays the steps one after another, msPerStep apart. */
    public void play(List<Step> steps, double msPerStep) {
        resetStates();
        timeline = new Timeline();
        for (int i = 0; i < steps.size(); i++) {
            Step s = steps.get(i);
            timeline.getKeyFrames().add(new KeyFrame(Duration.millis(i * msPerStep), e -> setState(s.nodeId(), s.state())));
        }
        timeline.play();
    }

    public void stop() {
        if (timeline != null) {
            timeline.stop();
        }
    }

    /** Shows or hides the rooms of one building. */
    public void expand(String buildingId, boolean show) {
        GNode b = nodes.get(buildingId);
        if (b == null || b.children.isEmpty()) {
            return;
        }
        b.expanded = show;
        for (GNode c : b.children) {
            c.group.setVisible(show);
            c.parentLine.setVisible(show);
        }
        if (show) {
            b.group.toFront();
        }
    }

    public void expandAll(boolean show) {
        for (GNode n : nodes.values()) {
            if (n.kind == Kind.BUILDING) {
                expand(n.id, show);
            }
        }
    }

    public void fit() {
        if (getWidth() <= 0 || getHeight() <= 0 || nodes.isEmpty()) {
            return;
        }
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (GNode n : nodes.values()) {
            if (n.kind == Kind.ROOM) {
                continue;
            }
            double r = n.kind == Kind.BUILDING ? R_BUILDING + 18 : R_PATH;
            minX = Math.min(minX, n.x - r);
            maxX = Math.max(maxX, n.x + r);
            minY = Math.min(minY, n.y - r);
            maxY = Math.max(maxY, n.y + r + 14);
        }
        double w = Math.max(1, maxX - minX);
        double h = Math.max(1, maxY - minY);
        scale = Math.max(0.1, Math.min((getWidth() - 2 * FIT_PADDING) / w, (getHeight() - 2 * FIT_PADDING) / h));
        tx = (getWidth() - w * scale) / 2 - minX * scale;
        ty = (getHeight() - h * scale) / 2 - minY * scale;
        applyCamera();
    }

    public void zoomIn()  { zoomAround(getWidth() / 2, getHeight() / 2, 1.25); }
    public void zoomOut() { zoomAround(getWidth() / 2, getHeight() / 2, 1 / 1.25); }

    /**
     * A plain breadth-first order over the path and building nodes, only so you can see the screen
     * working before the real algorithms are plugged in. Replace it with the steps from your backend.
     */
    public List<Step> previewBfsSteps(String startId) {
        Map<String, List<String>> adj = new HashMap<>();
        for (Road r : roads) {
            adj.computeIfAbsent(r.from().id(), k -> new ArrayList<>()).add(r.to().id());
            adj.computeIfAbsent(r.to().id(), k -> new ArrayList<>()).add(r.from().id());
        }
        List<Step> steps = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        seen.add(startId);
        queue.add(startId);
        steps.add(new Step(startId, State.FRONTIER));
        while (!queue.isEmpty()) {
            String u = queue.poll();
            steps.add(new Step(u, State.CURRENT));
            for (String v : adj.getOrDefault(u, List.of())) {
                if (seen.add(v)) {
                    queue.add(v);
                    steps.add(new Step(v, State.FRONTIER));
                }
            }
            steps.add(new Step(u, State.VISITED));
        }
        return steps;
    }

    // =====================================================================
    // Building the picture
    // =====================================================================

    private void build(MapLoader data, List<RoomData.Room> rooms) {
        // ---- path + building nodes, at the map's own positions ----
        for (MapNode m : data.nodes) {
            Kind kind = data.buildingIds.contains(m.id()) ? Kind.BUILDING : Kind.PATH;
            double radius = kind == Kind.BUILDING ? R_BUILDING : R_PATH;
            GNode g = new GNode(m.id(), m.name(), kind, m.x() * SPACING, m.y() * SPACING, radius);
            nodes.put(g.id, g);
        }

        // ---- roads first (they sit under the nodes) ----
        for (Road r : data.roads) {
            GNode a = nodes.get(r.from().id());
            GNode b = nodes.get(r.to().id());
            if (a == null || b == null) {
                continue;
            }
            Line line = new Line(a.x, a.y, b.x, b.y);
            line.setStroke(EDGE);
            line.setStrokeWidth(2);
            line.setMouseTransparent(true);
            edgeLayer.getChildren().add(line);
            roadLines.put(key(a.id, b.id), line);

            if (r.distance() > 0) {
                Text w = new Text(trim(r.distance()));
                w.setFont(Font.font("Verdana", FontWeight.BOLD, 10));
                w.setFill(WEIGHT);
                w.setStroke(BACKGROUND);
                w.setStrokeWidth(3);
                w.setX((a.x + b.x) / 2 - w.getLayoutBounds().getWidth() / 2);
                w.setY((a.y + b.y) / 2 + 4);
                w.setMouseTransparent(true);
                edgeLayer.getChildren().add(w);
                // paint the fill again on top of the halo
                Text fill = new Text(w.getText());
                fill.setFont(w.getFont());
                fill.setFill(WEIGHT);
                fill.setX(w.getX());
                fill.setY(w.getY());
                fill.setMouseTransparent(true);
                edgeLayer.getChildren().add(fill);
            }
        }

        // ---- rooms: children placed on one ring per floor around their building ----
        Map<String, List<RoomData.Room>> byBuilding = new LinkedHashMap<>();
        for (RoomData.Room room : rooms) {
            byBuilding.computeIfAbsent(room.buildingId(), k -> new ArrayList<>()).add(room);
        }
        for (Map.Entry<String, List<RoomData.Room>> e : byBuilding.entrySet()) {
            GNode parent = nodes.get(e.getKey());
            if (parent == null || parent.kind != Kind.BUILDING) {
                System.err.println("rooms csv: building '" + e.getKey() + "' is not a building node, its rooms are skipped");
                continue;
            }
            Map<String, List<RoomData.Room>> floors = new LinkedHashMap<>();
            List<RoomData.Room> sorted = new ArrayList<>(e.getValue());
            sorted.sort((p, q) -> Integer.compare(floorNumber(p.floor()), floorNumber(q.floor())));
            for (RoomData.Room room : sorted) {
                floors.computeIfAbsent(room.floor(), k -> new ArrayList<>()).add(room);
            }

            int ring = 0;
            for (List<RoomData.Room> onFloor : floors.values()) {
                double radius = RING_FIRST + ring * RING_STEP;
                for (int i = 0; i < onFloor.size(); i++) {
                    RoomData.Room room = onFloor.get(i);
                    double angle = -Math.PI / 2 + ring * 0.35 + i * 2 * Math.PI / onFloor.size();
                    GNode c = new GNode(room.id(), room.name(), Kind.ROOM,
                            parent.x + radius * Math.cos(angle), parent.y + radius * Math.sin(angle), R_ROOM);
                    c.label = room.label();
                    c.parentLine = new Line(parent.x, parent.y, c.x, c.y);
                    c.parentLine.setStroke(ROOM_STROKE);
                    c.parentLine.setStrokeWidth(1);
                    c.parentLine.setVisible(false);
                    c.parentLine.setMouseTransparent(true);
                    edgeLayer.getChildren().add(c.parentLine);
                    c.group.setVisible(false);
                    parent.children.add(c);
                    nodes.put(c.id, c);

                    Tooltip.install(c.circle, new Tooltip(room.name() + "\nFloor " + room.floor()
                            + (room.room().isEmpty() ? "" : "  (" + room.room() + ")")));
                }
                ring++;
            }
        }

        // ---- the nodes themselves ----
        for (GNode n : nodes.values()) {
            decorate(n);
            nodeLayer.getChildren().add(n.group);
        }
    }

    /** Fills a node's group: circle, label, name, badge, handlers. */
    private void decorate(GNode n) {
        n.circle.setFill(fillFor(n.kind, State.UNVISITED));
        n.circle.setStroke(strokeFor(n.kind));
        n.circle.setStrokeWidth(2);
        n.group.getChildren().add(n.circle);

        String inside;
        double fontSize;
        switch (n.kind) {
            case BUILDING -> {
                inside = n.id.startsWith("BLDG-") ? n.id.substring(5) : n.id;
                fontSize = Math.min(11, 46 / (inside.length() * 0.62));
            }
            case ROOM -> {
                inside = "";
                fontSize = 8;
                Text code = new Text(n.label);          // the room code sits under its little circle
                code.setFont(Font.font("Verdana", 8));
                code.setFill(TEXT);
                code.setX(n.x - code.getLayoutBounds().getWidth() / 2);
                code.setY(n.y + R_ROOM + 9);
                code.setMouseTransparent(true);
                n.group.getChildren().add(code);
            }
            default -> {
                inside = n.id.length() <= 3 ? n.id : n.name.substring(0, 1);
                fontSize = 9;
            }
        }
        if (!inside.isEmpty()) {
            Text t = new Text(inside);
            t.setFont(Font.font("Verdana", FontWeight.BOLD, fontSize));
            t.setFill(TEXT);
            t.setX(n.x - t.getLayoutBounds().getWidth() / 2);
            t.setY(n.y + fontSize * 0.35);
            t.setMouseTransparent(true);
            n.group.getChildren().add(t);
        }

        if (n.kind == Kind.BUILDING) {
            Text name = new Text(n.name);
            name.setFont(Font.font("Verdana", 11));
            name.setFill(TEXT);
            name.setX(n.x - name.getLayoutBounds().getWidth() / 2);
            name.setY(n.y + R_BUILDING + 13);
            name.setMouseTransparent(true);
            n.group.getChildren().add(name);
        }

        Tooltip.install(n.circle, new Tooltip(n.kind == Kind.ROOM ? n.name : n.name + "  [" + n.id + "]"));
        n.circle.setCursor(Cursor.HAND);
        n.circle.setOnMouseClicked(e -> {
            if (!e.isStillSincePress()) {
                return;   // it was a drag
            }
            if (e.getClickCount() == 2 && n.kind == Kind.BUILDING) {
                expand(n.id, !n.expanded);
            } else {
                onNodeClicked.accept(n.id);
            }
        });
    }

    // =====================================================================
    // Colors
    // =====================================================================

    private static Color fillFor(Kind kind, State state) {
        return switch (state) {
            case FRONTIER -> FRONTIER;
            case CURRENT -> CURRENT;
            case VISITED -> VISITED;
            case PATH -> ROUTE;
            default -> switch (kind) {
                case PATH -> PATH_FILL;
                case BUILDING -> BUILDING_FILL;
                case ROOM -> ROOM_FILL;
            };
        };
    }

    private static Color strokeFor(Kind kind) {
        return switch (kind) {
            case PATH -> PATH_STROKE;
            case BUILDING -> BUILDING_STROKE;
            case ROOM -> ROOM_STROKE;
        };
    }

    // =====================================================================
    // Camera: drag to pan, wheel to zoom
    // =====================================================================

    private void installCamera() {
        setOnMousePressed(e -> {
            lastX = e.getX();
            lastY = e.getY();
        });
        setOnMouseDragged(e -> {
            tx += e.getX() - lastX;
            ty += e.getY() - lastY;
            lastX = e.getX();
            lastY = e.getY();
            applyCamera();
        });
        setOnScroll(e -> zoomAround(e.getX(), e.getY(), e.getDeltaY() > 0 ? 1.1 : 1 / 1.1));
    }

    private void zoomAround(double px, double py, double factor) {
        double newScale = Math.max(0.1, Math.min(6, scale * factor));
        double k = newScale / scale;
        tx = px - (px - tx) * k;
        ty = py - (py - ty) * k;
        scale = newScale;
        applyCamera();
    }

    private void applyCamera() {
        camera.setToTransform(scale, 0, tx, 0, scale, ty);
    }

    private void fitOnce() {
        if (!fitted && getWidth() > 0 && getHeight() > 0) {
            fitted = true;
            fit();
        }
    }

    // =====================================================================
    // Small helpers
    // =====================================================================

    private static String key(String a, String b) {
        return a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
    }

    private static String trim(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
    }

    /** "3-4" -> 3, "2" -> 2, "" -> 0 */
    private static int floorNumber(String floor) {
        StringBuilder digits = new StringBuilder();
        for (char c : floor.toCharArray()) {
            if (Character.isDigit(c)) {
                digits.append(c);
            } else if (digits.length() > 0) {
                break;
            }
        }
        return digits.length() == 0 ? 0 : Integer.parseInt(digits.toString());
    }
}