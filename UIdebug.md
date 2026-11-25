# Map UI: nodes, buildings, and pathways

This note explains the current drawing/data path in `MapLoader`, `MainController`,
the small map records, and `MapCanvas`. It documents the code only; no Java or FXML
source is changed here.

## End-to-end flow

1. `MainController` constructs `MapLoader`, which reads the three CSV resources.
2. `MapLoader` turns building rows into building footprints and center nodes; location
   rows into intersection nodes; pathway rows into `Road` edges between those nodes.
3. `MainController.initialize()` gives the three lists to `MapCanvas`.
4. `MapCanvas` fits world coordinates into its resized canvas, then paints the
   background, roads, building polygons, route, node dots/labels, and endpoint markers.
5. Clicking within 14 screen pixels of a node passes that `MapNode` to the controller.
   The controller selects a start and destination and sends the calculated path back
   to `MapCanvas` for drawing.

## `MapLoader.java` — converting CSV rows into drawable data

- **Lines 1–12:** Declare the application package and import stream, character
  encoding, collection, and map types used to read CSVs and build the data lists.
- **Lines 14–28:** The class documentation describes the resource files and the
  intended conversion: building footprints and center nodes, location/intersection
  nodes, and graph edges from pathways.
- **Line 29:** Declares `MapLoader`; it is a data loader, not a visual JavaFX node.
- **Lines 31–33:** Create the three output lists: graph/drawable `nodes`, pathway
  `roads`, and polygon `buildings`.
- **Lines 35–36:** The constructor runs the load immediately. `byId` is a lookup
  table so pathway endpoint IDs can be resolved to the same `MapNode` objects.
- **Lines 38–45:** Read each building row and take its ID, display name, top-left
  world coordinate, width, and height from columns 0–5.
- **Lines 47–51:** Build the footprint as four corners, in order: top-left,
  top-right, bottom-right, bottom-left. `Building` stores these points for polygon
  drawing.
- **Lines 53–55:** Create a graph node at the rectangle's center, add it to `nodes`,
  and index it by the building ID. The node position is the center, not the
  rectangle's top-left corner.
- **Lines 58–63:** Read each locations row. Its ID and x/y coordinates become a
  node with an empty name; it is added to both `nodes` and `byId`. These are the
  pathway junctions/intermediate locations.
- **Lines 65–68:** Read pathway rows and look up their `from_id` and `to_id` in
  `byId`. This links each CSV edge to actual node coordinates.
- **Lines 69–72:** If either endpoint ID is unknown, print the bad row and skip
  that edge instead of creating an incomplete `Road`.
- **Lines 73–74:** Compute straight-line distance with the Euclidean formula
  (`hypot(dx, dy)`) and create a `Road` holding both endpoints and that weight.
- **Line 76:** Ends the constructor; the lists are now available to the controller.
- **Lines 78–80:** Section marker for the CSV helper methods.
- **Lines 82–84:** `readCsv` returns rows as arrays of strings and starts an empty
  result list.
- **Lines 85–89:** Open the requested classpath resource and fail explicitly if it
  is missing. The leading `/data/...` path is relative to the resources root.
- **Line 90:** Decode the resource as UTF-8 and wrap it in a buffered reader.
- **Lines 91–92:** Declare the line variable and mark the first nonblank line as
  the header.
- **Line 93:** Read the file one line at a time.
- **Line 94:** Remove a possible Excel byte-order mark and whitespace.
- **Lines 95–97:** Ignore blank lines.
- **Lines 98–101:** Ignore the first nonblank line as the CSV header.
- **Line 102:** Split a data line on commas; `-1` preserves empty trailing cells.
- **Lines 103–105:** Trim whitespace from every cell.
- **Line 106:** Append the parsed row to the result.
- **Line 107:** Ends the read loop.
- **Lines 108–110:** Convert checked I/O errors to `UncheckedIOException`, so load
  failures aren't silently swallowed.
- **Line 111:** Return the parsed rows.
- **Lines 114–116:** `num` converts a CSV coordinate or dimension to `double`.
- **Line 117:** Ends the class.

## Data records

- [`MapNode.java`](./src/main/java/com/dion/SmartCampusNavigation/MapNode.java),
  lines 1–5: a node is an immutable record with an ID, display name, and x/y world
  coordinates. It is graph data; it is not itself a JavaFX shape.
- [`Building.java`](./src/main/java/com/dion/SmartCampusNavigation/Building.java),
  lines 1–7: a building record contains its display name and ordered `{x, y}` corner
  points. `MapCanvas` uses these points to paint a polygon.
- [`Road.java`](./src/main/java/com/dion/SmartCampusNavigation/Road.java),
  lines 1–5: a road record holds its source node, destination node, and distance.
  The endpoints define the visible line; distance is used as the routing edge weight,
  not to determine the line's length on screen.

## `MainController.java` — handing loaded data to the canvas

- **Lines 1–7:** Package and imports for FXML injection, labels, the map container,
  and route lists.
- **Lines 9–13:** Declare the controller for the main FXML view.
- **Lines 15–19:** Fields injected by FXML. `mapContainer` is where the canvas is
  placed; the labels display current location, destination, and distance.
- **Lines 21–23:** Construct the `MapCanvas` and `MapLoader`. The loader reads its
  resources when it is constructed.
- **Lines 25–26:** Store the currently selected start and destination nodes.
- **Lines 28–30:** JavaFX calls `initialize()` after FXML fields have been injected.
- **Line 31:** Pass the loaded node, road, and building lists to the canvas.
- **Line 32:** Register the controller callback for node clicks.
- **Lines 34–35:** Add the canvas at child index 0, behind the existing floating
  information panel in the `StackPane`.
- **Lines 41–50:** On the first click (or after a completed selection), store the
  clicked node as the start, clear old route/markers, set the start marker, update
  labels, and return.
- **Lines 53–55:** On the next click, store the destination, set its marker, and
  update the destination label.
- **Lines 57–59:** Ask `DemoRouter` for a path through `data.roads`, then give the
  path to `MapCanvas`. The canvas draws it as a highlighted polyline.
- **Lines 61–64:** Display “no route found” if the returned path is empty.
- **Lines 65–70:** Sum straight-line segment distances between consecutive path
  nodes and display the rounded total.
- **Lines 73–78:** FXML-callable zoom and reset handlers forward those actions to
  the canvas.
- **Lines 80–88:** Clear the selected nodes, route, markers, and status labels.
- **Lines 90–95:** Update a label only when that optional FXML label was injected.
- **Line 96:** Ends the controller.

## `MapCanvas.java` — coordinate system, input, and drawing

### Setup and state

- **Lines 1–15:** Package and imports. `Canvas`/`GraphicsContext` provide immediate
  drawing; the other JavaFX imports provide mouse handling, colors, line styles, and
  text. Collections hold map data; `Consumer` carries click events to the controller.
- **Lines 17–26:** Document and declare the canvas. Map data remains in world
  coordinates; the camera applies scale and offsets to map it to screen pixels.
- **Lines 28–33:** Set camera limits, node hit radius, world road width, and padding
  around the fitted map.
- **Lines 35–45:** Define the background, building, road, route, and marker colors.
  `SELECT_COLOR` is declared but is not used by the current drawing methods.
- **Lines 47–53:** Store nodes, roads, buildings, current route, and start/end nodes.
- **Lines 55–59:** Store camera scale/offsets and whether the content has been fit
  to the current canvas size.
- **Lines 61–63:** Remember the last pointer position during a drag.
- **Lines 65–66:** Default click callback is a no-op until the controller supplies one.
- **Lines 68–81:** Constructor listeners redraw on resize and connect press, drag,
  release, click, and scroll events to their handlers. Scroll zooms around the
  pointer, using 1.1 in or its reciprocal out.

### Canvas sizing and public API

- **Lines 83–86:** Explain why the canvas overrides JavaFX sizing methods: a plain
  `Canvas` does not automatically resize inside the layout.
- **Lines 87–93:** Mark it resizable, give it no preferred/minimum size, and allow
  it to grow to the maximum size.
- **Lines 94–97:** On layout resize, set the underlying canvas width and height;
  the property listeners then trigger redraws.
- **Lines 99–101:** Mark the public interface used by the controller.
- **Lines 102–108:** `setMapData` replaces the three data lists, invalidates the
  previous camera fit, and redraws.
- **Lines 110–113:** `setRoute` stores the path (or an empty list for `null`) and
  redraws.
- **Lines 115–116:** Store the start or end node and redraw so its marker appears.
- **Line 118:** Store the callback invoked when a node is clicked.
- **Lines 120–126:** `clearSelection` removes endpoint markers and route, but keeps
  the current camera view.
- **Lines 128–132:** `resetView` recomputes the fit and redraws.
- **Lines 134–139:** `focusOn` centers a node using the current scale and redraws.
- **Lines 141–142:** Zoom-in and zoom-out buttons zoom around the canvas center.

### Coordinate conversion and interaction

- **Lines 144–146:** Section marker for coordinate conversion.
- **Lines 147–150:** Convert world coordinates to screen coordinates with
  `world * scale + offset`; the inverse helpers convert screen coordinates back to
  world coordinates (the current node hit-test only needs the forward conversion).
- **Lines 152–154:** Section marker for input handling.
- **Lines 155–158:** Save the pointer location when a press begins.
- **Lines 160–167:** While dragging, show a closed-hand cursor, move the camera
  offsets by the pointer delta, update the saved pointer, and redraw.
- **Lines 169–178:** Ignore click events that are actually the end of a drag.
  Otherwise find the nearest node under the pointer and invoke the controller
  callback when one is within the hit radius.
- **Lines 180–183:** Explain the cursor-anchored zoom calculation.
- **Lines 184–190:** Clamp the new scale to the configured minimum/maximum, compute
  the scale ratio, adjust offsets so the world point under the cursor stays fixed,
  save the scale, and redraw.
- **Lines 193–204:** `nodeAt` checks all nodes in screen coordinates. It selects the
  closest node no farther than `PICK_RADIUS_PX` (14 px); returns `null` if there is
  no hit.

### Fitting the map into the view

- **Lines 206–208:** Section marker for camera fitting.
- **Lines 209–212:** Do not fit if there are no nodes or the canvas has no size yet.
- **Lines 213–218:** Initialize and calculate the minimum/maximum x/y across all nodes.
- **Lines 219–224:** Expand those bounds to include every building corner as well.
- **Lines 225–228:** Calculate content dimensions and available canvas dimensions
  after leaving the configured pixel padding.
- **Line 230:** Choose the smaller width/height fit scale, clamped to the camera limits.
- **Lines 231–232:** Center the fitted world bounds in the canvas by setting offsets.
- **Line 233:** Mark the fit complete so ordinary redraws do not reset user pan/zoom.
- **Line 234:** Ends `fitToContent`.

### Redraw order and shape construction

- **Lines 236–238:** Explain that redraw is the single paint entry point.
- **Lines 239–244:** Read canvas dimensions and stop until both dimensions are positive.
- **Lines 245–247:** Fit the map on the first usable draw after data or size changes.
- **Line 249:** Get the JavaFX `GraphicsContext`, the drawing API for this canvas.
- **Lines 251–253:** Fill the canvas with the background color.
- **Lines 255–260:** Calculate a screen-scaled road width, set rounded line ends and
  joins, then paint each road twice: a wider gray outline and a narrower white fill.
- **Lines 262–263:** Paint building footprints after roads so buildings cover roads
  passing underneath them.
- **Lines 265–266:** Paint the selected route over buildings.
- **Lines 268–269:** Paint the same buildings a second time.
- **Lines 272–273:** Paint the route a second time. This duplicates work; the first
  route pass is partly covered by the second building pass, while this later route
  pass makes the route visible above it.
- **Lines 275–276:** Draw node dots and labels above the route/buildings.
- **Lines 278–280:** Draw start and destination markers last so they are not covered.
- **Line 281:** Ends `redraw`.
- **Lines 283–285:** Start `drawBuildings`, set the outline width, and iterate the
  building footprints.
- **Lines 286–292:** Allocate x/y arrays and convert every stored world corner to
  screen coordinates.
- **Lines 293–296:** Fill the polygon with the building fill color and stroke its
  border with the building outline color.
- **Lines 297–298:** End the building loop and method.
- **Lines 300–303:** Start `drawRoads`, set stroke color/width, and iterate roads.
- **Lines 304–306:** Draw each road as a straight line from its source node's
  screen position to its destination node's screen position.
- **Line 307:** Ends `drawRoads`.
- **Lines 309–312:** Start route drawing; do nothing for paths shorter than two nodes.
- **Lines 313–318:** Convert all route nodes into screen-space x/y arrays.
- **Lines 319–321:** Draw a wider dark-blue route outline.
- **Lines 322–324:** Draw a narrower bright-blue route fill over that outline.
- **Line 325:** Ends `drawRoute`.
- **Lines 327–330:** Set node-label font and centered alignment. Labels are enabled
  only when the map scale is at least 0.6 to avoid clutter when zoomed far out.
- **Lines 331–339:** For each node, convert its position, draw a 7-pixel dark dot,
  and draw its name above it when labels are enabled. Location nodes have empty
  names, so they appear as dots without visible text.
- **Line 340:** Ends `drawNodes`.
- **Lines 342–343:** Declare the label helper; its comment describes the white halo.
- **Lines 344–346:** Stroke the text with a translucent white, 3-pixel halo.
- **Lines 347–348:** Fill the text in dark gray over the halo.
- **Line 349:** Ends `drawLabel`.
- **Lines 351–354:** Start marker drawing and return immediately for a `null` node.
- **Lines 355–356:** Convert the marker node's world position to screen coordinates.
- **Lines 357–361:** Draw the colored 18-pixel circle and its 3-pixel white border.
- **Line 362:** Ends `drawMarker`.
- **Lines 364–366:** `clamp` returns a value bounded by the supplied lower/upper limits.
- **Line 367:** Ends `MapCanvas`.

## What “node becomes a shape” means here

A `MapNode` is graph/location data, not a `Circle` or other JavaFX `Shape`. The
`MapCanvas.drawNodes()` method renders each node directly onto the canvas as a small
filled oval, with optional text. A building also has a center `MapNode` for graph
connectivity and a separate `Building` footprint for its polygon. Thus the building
rectangle and its graph node are related by coordinates but are drawn by separate
methods.

A pathway row likewise does not become a JavaFX shape object. `MapLoader` resolves
its endpoint IDs into `MapNode` references and creates a `Road`; `drawRoads()` turns
that pair of coordinates into a painted line. The line's visual thickness comes
from the canvas road-width settings. Its stored `distance` is for route cost.

One interaction detail: hit-testing checks node centers only. Clicking a building
polygon away from its center does not select the building; clicking close to its
center node does.

## Routing of screens

The **Navigate** button replaces the home screen with the dashboard inside the
existing JavaFX window. It does not open a second `Stage` or run another application.

### Startup

- [`Main.java`](./src/main/java/com/dion/SmartCampusNavigation/Main.java), lines
  14–16: `start()` loads `/fxml/main.fxml` and creates its root node.
- Lines 18–21: That root is placed in a new `Scene`, assigned to the primary stage,
  and shown. This is the application's initial screen.
- [`main.fxml`](./src/main/resources/fxml/main.fxml), line 14: `fx:controller`
  associates the home screen with `HomeController`. Each FXML screen has its own
  controller so the home screen does not use the dashboard's map-specific controller.

### Button-to-dashboard handoff

- `main.fxml`, line 45: the Navigate button's `onAction="#onNavigate"` connects its
  click to the `onNavigate` handler in the FXML's controller.
- [`HomeController.java`](./src/main/java/com/dion/SmartCampusNavigation/HomeController.java),
  lines 13–14: `@FXML` exposes the private handler to FXML. The `ActionEvent`
  provides the clicked button as the event source.
- Line 15: `FXMLLoader` locates `/fxml/dashboard.fxml` from the classpath.
- Line 16: `loader.load()` parses the dashboard layout and creates its JavaFX nodes.
  It also creates and initializes the controller named by that FXML.
- [`dashboard.fxml`](./src/main/resources/fxml/dashboard.fxml), line 13: its
  `fx:controller` selects `MainController`, which initializes the map.
- Line 17: the clicked button is a JavaFX `Node`; its current `Scene` gets the
  dashboard root via `setRoot(dashboard)`. The same scene and stage stay open, but
  their displayed content changes from the home screen to the dashboard.
- `HomeController.java`, lines 18–19: close the handler and controller.

### Why use a separate `HomeController`?

`MainController` expects dashboard-specific FXML fields such as `mapContainer` and
sets up the map during `initialize()`. The home FXML does not contain those fields.
Giving the home screen `MainController` would therefore couple it to the wrong view.
`HomeController` handles only the home screen's navigation action; after the dashboard
loads, its own `MainController` takes over.

To add another screen transition, give the source FXML a controller, wire the button
with `onAction="#handlerName"`, then have that controller load the destination FXML
and call `setRoot()` on the current scene. The destination FXML's `fx:controller`
determines which controller initializes that screen.