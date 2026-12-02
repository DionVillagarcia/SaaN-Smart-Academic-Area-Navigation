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
- **Lines 9–13:** Declare the controller for the separate canvas-map UI. The
  current `main.fxml` uses `HomeController`, and `dashboard.fxml` uses
  `DashboardController`; neither selects `MainController`.
- **Lines 15–19:** Fields intended for a compatible map FXML. `mapContainer` is
  where the canvas is placed; the optional labels display current location,
  destination, and distance. The current FXML files do not provide all of these
  IDs, so they cannot be swapped to this controller as-is.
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

## Complete file guide: `src/main/`

The current source tree contains two navigation implementations: the active
FXML/SQLite route-selection screen and a separate canvas map implementation. The
file descriptions below explain which code is connected to the active launch flow
and which code is currently separate.

### Java source

#### Application and controllers

- [`Main.java`](./src/main/java/com/dion/SmartCampusNavigation/Main.java) is the
  configured JavaFX entry point. `main()` calls `Application.launch()`; `start()`
  loads `/fxml/main.fxml`, creates the scene, and displays the primary stage. Its
  class comment says the FXML creates `MainController`, but the current FXML names
  `controller.HomeController`.
- [`Dashboard.java`](./src/main/java/com/dion/SmartCampusNavigation/Dashboard.java)
  is an alternate JavaFX entry point that loads `/fxml/dashboard.fxml` directly.
  The Maven plugin is configured to launch `Main`, not this class.
- [`controller/HomeController.java`](./src/main/java/com/dion/SmartCampusNavigation/controller/HomeController.java)
  handles the home screen's Navigate action. `onNavigate()` loads the dashboard
  FXML and replaces the current scene root.
- [`controller/DashboardController.java`](./src/main/java/com/dion/SmartCampusNavigation/controller/DashboardController.java)
  controls the database-backed route form. `initialize()` initializes and reloads
  the SQLite data, fills the building selectors, and checks the database connection.
  `onFindRoute()` validates both selections, calls `RouteServices`, and displays
  the named route and whether its cost is physical or temporary.
- [`controller/AlgorithmController.java`](./src/main/java/com/dion/SmartCampusNavigation/controller/AlgorithmController.java)
  is an empty controller placeholder; it currently has no behavior.
- [`controller/HelpController.java`](./src/main/java/com/dion/SmartCampusNavigation/controller/HelpController.java)
  is an empty controller placeholder; it currently has no behavior.
- [`MainController.java`](./src/main/java/com/dion/SmartCampusNavigation/MainController.java)
  controls the separate canvas-map implementation. It loads map data, forwards node
  clicks to the route calculation, and updates optional status labels. It is not the
  controller named by the current `main.fxml` or `dashboard.fxml`.

#### Canvas map and demo routing

- [`MapLoader.java`](./src/main/java/com/dion/SmartCampusNavigation/MapLoader.java)
  reads map CSV rows and builds drawable building footprints, nodes, and roads.
  Its expected geometry columns are described in the existing MapLoader section
  above; compare them with the current CSV schemas in the resource notes below.
- [`MapCanvas.java`](./src/main/java/com/dion/SmartCampusNavigation/MapCanvas.java)
  is the resizable JavaFX canvas. `redraw()` paints roads, footprints, routes, node
  labels, and endpoint markers; the input handlers implement pan, zoom, and node
  selection. See the detailed drawing and coordinate-conversion notes above.
- [`DemoRouter.java`](./src/main/java/com/dion/SmartCampusNavigation/DemoRouter.java)
  is a Dijkstra-style router for the canvas map. It treats each `Road` as
  bidirectional, tracks best distances and predecessors, and returns an empty list
  when the destination cannot be reached.
- [`SampleData.java`](./src/main/java/com/dion/SmartCampusNavigation/SampleData.java)
  builds an in-memory example campus: named nodes, Euclidean-weighted roads, and
  rectangular building footprints. It is demo data and is not loaded by the current
  dashboard controller.
- [`MapNode.java`](./src/main/java/com/dion/SmartCampusNavigation/MapNode.java)
  is an immutable canvas-map node with an ID, display name, and world x/y position.
- [`Road.java`](./src/main/java/com/dion/SmartCampusNavigation/Road.java)
  stores the two canvas-map endpoint nodes and their distance.
- [`Building.java`](./src/main/java/com/dion/SmartCampusNavigation/Building.java)
  stores a display name and ordered polygon corners for drawing. This is distinct
  from `model/Building.java`, which represents a database building.

#### Graph and routing algorithms

- [`graph/Graph.java`](./src/main/java/com/dion/SmartCampusNavigation/graph/Graph.java)
  stores a directed adjacency list keyed by node ID. `addDirectedEdge()` registers
  both endpoint nodes and adds the edge only to the source node's outgoing list.
- [`algorithms/Dijkstra.java`](./src/main/java/com/dion/SmartCampusNavigation/algorithms/Dijkstra.java)
  implements shortest paths over `Graph` with a priority queue. `findShortestPath()`
  returns a `Path` containing node IDs, total cost, and the number of temporary-weight
  edges; unreachable paths are represented explicitly.
- [`algorithms/DFS.java`](./src/main/java/com/dion/SmartCampusNavigation/algorithms/DFS.java),
  [`algorithms/PrimMST.java`](./src/main/java/com/dion/SmartCampusNavigation/algorithms/PrimMST.java),
  [`algorithms/Search.java`](./src/main/java/com/dion/SmartCampusNavigation/algorithms/Search.java),
  and [`algorithms/Sort.java`](./src/main/java/com/dion/SmartCampusNavigation/algorithms/Sort.java)
  are currently empty placeholders. Their names indicate intended algorithm topics,
  but they do not yet implement traversal, spanning-tree, search, or sorting logic.

#### Database models and loading

- [`model/Building.java`](./src/main/java/com/dion/SmartCampusNavigation/model/Building.java)
  is the immutable database record containing `buildingId` and `buildingName`.
- [`model/Location.java`](./src/main/java/com/dion/SmartCampusNavigation/model/Location.java)
  is the immutable room/location record: location ID, parent building ID, floor,
  room, and display name.
- [`model/Edge.java`](./src/main/java/com/dion/SmartCampusNavigation/model/Edge.java)
  represents a directed pathway between node IDs. It validates IDs and nonnegative
  distances. A null distance uses `TEMPORARY_WEIGHT` (1.0); `usesTemporaryWeight()`
  lets route results disclose that fallback.
- [`data/CampusDataLoader.java`](./src/main/java/com/dion/SmartCampusNavigation/data/CampusDataLoader.java)
  creates and refreshes the SQLite `buildings`, `locations`, and `pathways` tables
  from the CSV resources. `initializeAndLoad()` reloads all three tables in one
  transaction and rolls back on failure. `ensurePathwaySchema()` handles the
  supported older pathway schema. Its nested `CsvReader` validates headers, parses
  quoted CSV fields, and includes resource and line details in format errors.
- The default SQLite URL is `jdbc:sqlite:campus.db`; the JVM property
  `campus.db.url` can override it. `openConnection()` enables SQLite foreign keys.

#### Services

- [`services/RouteServices.java`](./src/main/java/com/dion/SmartCampusNavigation/services/RouteServices.java)
  is the database routing layer. It lists buildings, reads pathway edges into a
  directed `Graph`, runs `Dijkstra`, and resolves either building IDs or location
  IDs to their parent buildings.
- [`services/LocationServices.java`](./src/main/java/com/dion/SmartCampusNavigation/services/LocationServices.java)
  is currently an empty placeholder.
- [`services/SearchServices.java`](./src/main/java/com/dion/SmartCampusNavigation/services/SearchServices.java)
  is currently an empty placeholder.

### Resources

#### FXML views

- [`fxml/main.fxml`](./src/main/resources/fxml/main.fxml) defines the home screen and
  its Navigate button. Its `fx:controller` is
  `com.dion.SmartCampusNavigation.controller.HomeController`; the button's
  `onAction="#onNavigate"` must match that controller method.
- [`fxml/dashboard.fxml`](./src/main/resources/fxml/dashboard.fxml) defines the
  dashboard sidebar and building-to-building route form. Its controller is
  `DashboardController`; the `fx:id` fields and `onFindRoute` handler connect the
  form to that controller.
- [`fxml/help.fxml`](./src/main/resources/fxml/help.fxml) is a minimal standalone
  Help layout. The current file has `//this is the default screen` after its closing
  `</VBox>` root; that trailing text is not a valid XML comment and may prevent the
  FXML from loading.
- [`fxml/algorithms.fxml`](./src/main/resources/fxml/algorithms.fxml) is a minimal
  VBox containing a “Smart Campus Navigation” label; it currently has no controller
  or algorithm-selection behavior.

#### Styles and icons

- [`css/style.css`](./src/main/resources/css/style.css) defines background, sidebar,
  navigation-button, hover/pressed/active, and map-container styles. The current
  FXML files do not attach this stylesheet, and no Java resource reference to it
  appears in `src/main`; its rules may therefore not be applied. The `nav-button`
  rule also spells `-fx-background-color` as `-fx-backround-color`, and the custom
  `-app-text`, `-app-hover`, and `-app-primary` values are not defined in this file.
- [`css/add_24dp_E3E3E3_FILL0_wght400_GRAD0_opsz24.svg`](./src/main/resources/css/add_24dp_E3E3E3_FILL0_wght400_GRAD0_opsz24.svg)
  is a 24×24 light-gray plus icon.
- [`css/remove_24dp_E3E3E3_FILL0_wght400_GRAD0_opsz24.svg`](./src/main/resources/css/remove_24dp_E3E3E3_FILL0_wght400_GRAD0_opsz24.svg)
  is a 24×24 light-gray minus icon.
- [`css/arrow_drop_down_24dp_E3E3E3_FILL0_wght400_GRAD0_opsz24.svg`](./src/main/resources/css/arrow_drop_down_24dp_E3E3E3_FILL0_wght400_GRAD0_opsz24.svg)
  and [`css/arrow_drop_up_24dp_E3E3E3_FILL0_wght400_GRAD0_opsz24.svg`](./src/main/resources/css/arrow_drop_up_24dp_E3E3E3_FILL0_wght400_GRAD0_opsz24.svg)
  are 24×24 light-gray down/up chevrons.
- [`css/home_24dp_E3E3E3_FILL0_wght400_GRAD0_opsz24.svg`](./src/main/resources/css/home_24dp_E3E3E3_FILL0_wght400_GRAD0_opsz24.svg)
  is a 24×24 light-gray home icon. The dashboard FXML currently draws its own home
  symbol with an inline `SVGPath` instead of referencing this file.

#### CSV data

- [`data/building.csv`](./src/main/resources/data/building.csv) lists campus
  buildings by `building_id` and `building_name`.
- [`data/locations.csv`](./src/main/resources/data/locations.csv) lists locations by
  `location_id`, parent `building_id`, `floor`, `room`, and `location_name`.
- [`data/pathways.csv`](./src/main/resources/data/pathways.csv) lists directed
  `from_node_id`/`to_node_id` pathway pairs. The current file has no distance column,
  so the database loader stores null distances and routing uses the temporary weight
  of 1 for those edges.

### How the active screens and data connect

The configured launch path is `Main` → `main.fxml` → `HomeController` → (Navigate)
`dashboard.fxml` → `DashboardController` → `CampusDataLoader` and `RouteServices`
→ `Graph` and `Dijkstra`. The canvas path (`MainController`, `MapLoader`,
`MapCanvas`, and `DemoRouter`) is separate and is not currently selected by these
FXML controllers.

There is a schema mismatch between the canvas loader and current CSV data:
`MapLoader` expects `building.csv` rows to contain six fields
(`building_id, building_name, x, y, width, height`) and `locations.csv` rows to
contain junction IDs and x/y coordinates. The checked-in files instead use the
database schemas described above. `CampusDataLoader` is the loader compatible with
the current CSV files; the canvas map needs a matching geometry dataset or an
updated loader before it can consume them.

## Routing of screens

The **Navigate** button replaces the home screen with the dashboard inside the
existing JavaFX window. It does not open a second `Stage` or run another application.

### Startup

- [`Main.java`](./src/main/java/com/dion/SmartCampusNavigation/Main.java), lines
  14–16: `start()` loads `/fxml/main.fxml` and creates its root node.
- Lines 18–21: That root is placed in a new `Scene`, assigned to the primary stage,
  and shown. This is the application's initial screen.
- [`main.fxml`](./src/main/resources/fxml/main.fxml): `fx:controller` associates
  the home screen with `com.dion.SmartCampusNavigation.controller.HomeController`.
  Each FXML screen has its own controller, so the home screen does not use the
  separate canvas-map `MainController`.

### Button-to-dashboard handoff

- `main.fxml`, line 45: the Navigate button's `onAction="#onNavigate"` connects its
  click to the `onNavigate` handler in the FXML's controller.
- [`controller/HomeController.java`](./src/main/java/com/dion/SmartCampusNavigation/controller/HomeController.java):
  `@FXML` exposes the private handler to FXML. The `ActionEvent` provides the
  clicked button as the event source.
- Line 15: `FXMLLoader` locates `/fxml/dashboard.fxml` from the classpath.
- Line 16: `loader.load()` parses the dashboard layout and creates its JavaFX nodes.
  It also creates and initializes the controller named by that FXML.
- [`dashboard.fxml`](./src/main/resources/fxml/dashboard.fxml): its controller is
  `DashboardController`, which loads SQLite data and handles the route form. It
  does not initialize the canvas map.
- Line 17: the clicked button is a JavaFX `Node`; its current `Scene` gets the
  dashboard root via `setRoot(dashboard)`. The same scene and stage stay open, but
  their displayed content changes from the home screen to the dashboard.
- `HomeController.java`, lines 18–19: close the handler and controller.

### Dashboard-to-home handoff

- In `dashboard.fxml`, add the attribute `onAction="#onHome"` to the existing
  Home `<Button>` (currently line 28); keep its `SVGPath` child. The `#` tells FXML
  to call a method named `onHome` on the controller declared by the root's
  `fx:controller`.
- In `DashboardController.java`, import the types used by the event handler near
  the top of the file: `ActionEvent`, `FXML`, `FXMLLoader`, `Node`, and `Parent`
  (currently lines 7–11). `IOException` is already imported at line 17.
- Put the handler inside `DashboardController`, after its fields and before
  `initialize()` (currently lines 33–37):

  ```java
  @FXML
  private void onHome(ActionEvent event) throws IOException {
      Parent home = FXMLLoader.load(getClass().getResource("/fxml/main.fxml"));
      ((Node) event.getSource()).getScene().setRoot(home);
  }
  ```

- `@FXML` allows the private method to be called from FXML. `ActionEvent` gives
  access to the clicked button; casting its source to `Node` gets the existing
  scene. `getResource("/fxml/main.fxml")` resolves the view from the resources
  root, and `setRoot(home)` replaces the content without creating another stage.
- For the opposite direction, `main.fxml` puts `onAction="#onNavigate"` on its
  Navigate button (line 44); `HomeController.onNavigate()` uses the same pattern
  with `/fxml/dashboard.fxml`.
- Loading `main.fxml` creates its `HomeController` again, so the Navigate button
  remains connected and can return to the dashboard.

### Why use a separate `HomeController`?

`MainController` expects map-specific FXML fields such as `mapContainer` and sets
up the canvas during `initialize()`. The home FXML does not contain those fields,
and the dashboard FXML uses a `StackPane` with the same `mapContainer` ID for its
route form but does not provide the other map fields or initialize `MapCanvas`.
`HomeController` handles only the home screen's navigation action, while
`DashboardController` handles the database-backed route form. The separate canvas
path also expects geometry columns that are absent from the current CSV files.

To add another screen transition, give the source FXML a controller, wire the button
with `onAction="#handlerName"`, then have that controller load the destination FXML
and call `setRoot()` on the current scene. The destination FXML's `fx:controller`
determines which controller initializes that screen.

## Running the JavaFX application

Run the app from the project root (`C:\Users\Arianney\Desktop\Projects`) with:

```text
mvn -f .\pom.xml javafx:run
```

The `javafx-maven-plugin` is configured with `com.dion.SmartCampusNavigation.Main`
and supplies the JavaFX runtime dependencies declared in the POM. Use this Maven
goal instead of launching `Main` directly with a Java command or a debugger
configuration that omits Maven dependencies. The workspace also contains nested
copies with the same Maven artifact ID and main class, so invoking the root POM
explicitly avoids selecting one of those other project copies.

If launch output contains `NoClassDefFoundError: javafx/application/Application`,
the JVM was started without JavaFX on its runtime classpath. This happens before
`Main.start()` and is a launch configuration issue, not an FXML navigation error.

If Maven reports `No plugin found for prefix 'java'`, it received a malformed
goal. Keep `javafx:run` together as one goal, exactly as shown above; Maven must
resolve the `javafx` plugin prefix, not `java`.

## Current controller wiring

`main.fxml` names `controller.HomeController`; its Navigate button loads
`dashboard.fxml` into the existing scene. `dashboard.fxml` names
`controller.DashboardController`, and its Shortest Route button invokes
`onFindRoute()`. Its Home icon button calls `onHome()` to return to `main.fxml`.
`Dashboard.java` is an alternate launcher for that same FXML.
The canvas-map `MainController` is not referenced by either screen, and remains
separate from the database-backed dashboard routing flow.

## Work log: route and dashboard map fixes (2026-11-28)

This section records changes made after the controller wiring above was documented.
The existing notes above were left unchanged.

### Routing and SQLite fixes

- The Dijkstra implementation used `Edge.weight()` and
  `Edge.usesTemporaryWeight()`, but those methods were missing from
  `model/Edge.java`, preventing the Maven build. Added both methods and
  `Edge.TEMPORARY_WEIGHT = 1.0`. A null distance now gets the temporary weight;
  an actual zero distance remains zero.
- The current `pathways.csv` uses `from`, `to`, and `distance_m`, while
  `CampusDataLoader` previously required `from_node_id`, `to_node_id`, and
  `distance`. The loader now accepts either header convention and strips a BOM from
  the header. It continues storing rows in the SQLite `from_node_id`, `to_node_id`,
  and `distance` columns.
- Campus pathway rows describe map connections, not one-way travel. `RouteServices`
  now adds a reverse graph edge for each database pathway row; the general
  `Graph.addDirectedEdge()` behavior remains directed.

### Dashboard map integration

- `DashboardController` now creates `MapLoader` and `MapCanvas`, stores map nodes by
  ID, and adds the canvas behind the controls in the FXML `mapContainer`.
- Selecting endpoints in the existing building selectors still works. Clicking two
  map nodes also sets the start and destination selectors and invokes the same
  database-backed Dijkstra route.
- On a successful route, the controller resolves every route node ID to its
  `MapNode`, sets the start/end markers, and draws the route on the canvas. It
  reports a missing map node instead of silently drawing an incomplete path.
- `dashboard.fxml` keeps the controls over the map, adds a short map-selection
  instruction, and lets clicks outside the control panel pass through to the map.
- The dashboard reports connection failures, unreachable routes, and SQL route
  failures in its status/result labels.

### Tests and verification performed

- Updated `CampusDataLoaderTest` expectations to match the current CSV data rather
  than removed waypoint IDs. Added checks for bidirectional connectivity, temporary
  versus real-zero edge weights, and that database route IDs exist in the map data.
- `mvn clean -Dtest=CampusDataLoaderTest test` passed after the routing/SQLite fixes.
- `mvn test` passed after dashboard map integration: 7 tests, 0 failures, 0 errors.
  The map layout prints distance-fit warnings for inconsistent pathway constraints;
  they do not fail the tests.
- Started the configured JavaFX `Main` through the Java debugger. The running
  instance was not relaunched after the later dashboard-map edits, so restart or
  reload it to ensure the current FXML/controller is displayed.
- Later VS Code diagnostics claimed `DashboardController` had duplicate
  `onFindRoute()` and an unresolved `selected` variable. The saved source contained
  one `onFindRoute()` and no `selected` reference; `mvn -DskipTests compile`
  succeeded. The diagnostics appeared stale, and no editor-buffer changes were
  made.

/****************************************************/
## Detailed UI implementation and Dijkstra integration

This section adds a source-oriented walkthrough of how the current dashboard UI is
assembled, how each interactive element behaves, and how the active route flow
connects to Dijkstra. It supplements the earlier notes rather than replacing them.
For current wiring, compare the root `pom.xml`, `Dashboard.java`,
`dashboard.fxml`, `DashboardController.java`, `RouteServices.java`, and
`algorithms/Dijkstra.java`.

### 1. Screen startup and navigation

The root `pom.xml` configures the JavaFX Maven plugin to start
`com.dion.SmartCampusNavigation.Dashboard`. `Dashboard.start()` loads
`/fxml/main.fxml`, creates the JavaFX `Scene`, attaches `/css/style.css`, and shows
the primary `Stage`. The initial FXML root is a home screen; it is not the campus
map itself.

`main.fxml` declares `HomeController` as its `fx:controller`. Its Navigate button
uses `onAction="#onNavigate"`. When clicked, `HomeController` loads
`/fxml/dashboard.fxml` and replaces the root of the button's existing scene with
the dashboard root. The same stage and scene remain in use. Loading the dashboard
FXML creates a `DashboardController` and JavaFX calls its `initialize()` method
after FXML has populated the `@FXML` fields.

The dashboard's Home button follows the reverse transition: `onHome()` loads
`main.fxml` and replaces the scene root. The sidebar's Dashboard action stays on
the current dashboard; the Algorithm, Help, and Settings menu actions load their
corresponding FXML roots using the same `setRoot()` pattern.

The UI must be understood as two layers:

1. **FXML controls/layout:** `dashboard.fxml` declares a `BorderPane` with a
   sidebar on the left and a map area in the center. The center is a `StackPane`
   with `fx:id="mapContainer"`. Its child route panel is ordinary FXML (labels,
   editable `ComboBox` controls, a button, and a result label).
2. **Canvas map:** `DashboardController.initializeMap()` constructs `MapCanvas`,
   loads map geometry through `MapLoader`, and inserts the canvas at child index
   zero in `mapContainer`. The route panel is already another child of that
   `StackPane`, so it appears above the canvas. The panel consumes clicks inside
   its bounds; map clicks are available in uncovered portions of the map area.

`Dashboard.java` is the configured launcher for this FXML flow. `Main.java` also
contains a separate, programmatically built route/directory interface and has a
walking/vehicle toggle, but the root Maven plugin does not launch that class. Keep
its controls distinct from the FXML dashboard when describing the active UI.

### 2. Dashboard layout: what the user sees

The dashboard root is a JavaFX `BorderPane` with two principal regions:

- **Left navigation sidebar:** a vertical `VBox` contains a Home button, Dashboard
  button, Algorithm menu, Help button, and Settings button. The menu entries
  connect to FXML navigation handlers in `DashboardController`.
- **Center map workspace:** a `StackPane` fills the remaining area. The resizable
  map canvas is the background layer. A compact route panel sits at the lower-left
  over it and contains:
  - a connection/data-loading status label;
  - instructions to choose endpoints or click map nodes;
  - editable Current location and Destination selectors;
  - the Find shortest route action;
  - a wrapped route-result label.

The layout uses CSS classes rather than styling every control inline. In
`style.css`, `.route-panel` defines a translucent white panel, rounded border,
shadow, and padding; nested label classes distinguish explanatory text, field
labels, connection state, and route results. `.route-combo` sets selector sizing,
and `.route-button` sets the primary action's dimensions and colors. The launcher
attaches this stylesheet to the scene, so CSS classes in the FXML can resolve.

The sidebar and map are separate concerns: FXML owns the controls and their
placement, while `MapCanvas` performs custom drawing with JavaFX `Canvas` and
`GraphicsContext`. Buildings and roads drawn by `MapCanvas` are not FXML nodes
individually; they are painted pixels that are redrawn when the canvas size, camera,
selection, or route changes.

### 3. Initialization and data ownership

`DashboardController.initialize()` starts map setup and database setup for the
dashboard:

1. `initializeMap()` creates a `MapCanvas` and a `MapLoader`.
2. `MapLoader` reads classpath CSV resources and creates map-specific
   `MapNode`, `Road`, and polygon `Building` objects. It keeps an ID-to-`MapNode`
   lookup in the controller, passes the node/road/building lists to the canvas,
   registers `onMapNodeClicked`, and adds the canvas behind the FXML panel.
3. `CampusDataLoader.initializeAndLoad()` creates/refreshes the SQLite tables from
   campus data inside a transaction. The controller creates `RouteServices` with
   this loader, checks the database connection, and asks the service for node and
   building records.
4. The selectors are populated from the map's graph nodes where available. Their
   option objects use the model `Building` record as a convenient `(id, display
   name)` pair, including for junction nodes; the selector type does not imply
   that every selectable endpoint is literally a building.
5. The controller builds display-name lookups and installs custom ComboBox cells
   and text converters. If data loading fails, the connection/status label reports
   the error; route lookup is guarded and reports map-loading or SQL failures to
   the result label.

There are deliberately two representations of overlapping campus data:

- `MapLoader` reads screen geometry. It uses `building.csv` for building rectangle
  coordinates and optional node positions, `nodes.csv` for named graph nodes and
  positioned junctions, and `pathways.csv` to resolve visible road endpoints.
- `CampusDataLoader` reads routing/directory data into SQLite: building names,
  room/location metadata, graph node names and `pass_through` values, and pathway
  endpoints, distances, and road types.
- `RouteServices` queries SQLite and makes a routing `Graph`. It does not ask the
  canvas to calculate a path.

The route output is rendered by matching each returned node ID to the map-side
`MapNode` lookup. The IDs in the DB graph and map geometry must agree. If a valid
database path contains an ID with no corresponding map position, the controller
clears the displayed route and reports `Map data is missing route node: <id>`
instead of drawing only part of the path.

### 4. Endpoint selectors and text search

The two `ComboBox<Building>` controls are editable, allowing both popup selection
and typing. The controller configures each dropdown to:

- display a building/node name in its button cell and popup rows, with a tooltip
  for the displayed name;
- maintain the editable text and selected `Building` value together, because
  JavaFX can otherwise replace a committed selection while the popup is closing;
- filter the available option list by a name or ID prefix, case-insensitively;
- avoid silently selecting the first filtered result when the list is rebuilt;
- commit an exact ID or name when Enter is pressed, when the editor loses focus,
  or when its action is fired;
- restore the full option list when the popup closes.

Typing a partial or unknown string is not treated as a valid endpoint. Before
routing, `resolveBuildingInput()` checks the selected item or resolves the editor
text against known names/IDs. If either endpoint is unresolved, `onFindRoute()`
reports that both a current location and destination must be selected and does not
call the route service.

Although the controls are named for locations/buildings, their options are
populated from map graph nodes. Consequently, a user can choose a junction
directly, not only a building. The `selectedStartId` and
`selectedDestinationId` fields preserve clicked-node IDs even where the node is not
an item in the selectors.

### 5. Selecting endpoints by clicking the map

`MapCanvas` is responsible for translating screen clicks into map-node callbacks.
Its click handler ignores the click event generated at the end of a drag, checks
the screen-space distance to every node, and accepts a hit within
`PICK_RADIUS_PX` (14 pixels). It passes the closest hit to the callback registered
by `DashboardController`.

The dashboard treats map selection as a two-step state machine:

1. If no start is selected, or a previous destination already exists, the clicked
   node becomes the new start. The old destination selector and prior route are
   cleared, the start marker is drawn, and the result label asks for a destination.
2. If a start exists and there is no destination yet, the clicked node becomes the
   destination. When it is represented in the dropdown, the controller also
   selects it there; otherwise it stores the node ID directly. It then invokes the
   same `onFindRoute()` method used by the Find shortest route button.

This shared handler is important: map clicks and ComboBox selection do not
implement separate route algorithms. Both paths eventually validate the endpoint
IDs, call the same `RouteServices` method, and draw the same returned route.

`MapCanvas` separately owns pan/zoom behavior. Dragging changes camera offsets.
Scrolling zooms around the pointer; explicit zoom helpers zoom around the canvas
center. Camera scaling and offsets transform world coordinates to screen pixels.
They do not change graph distances or influence which route Dijkstra returns.

### 6. The active UI-to-Dijkstra call chain

For the FXML dashboard, the end-to-end route call is:

```text
Find shortest route button
  -> dashboard.fxml onAction="#onFindRoute"
  -> DashboardController.onFindRoute()
  -> RouteServices.findGraphRoute(startId, endId, Dijkstra.Mode.WALKING)
  -> SQLite nodes + pathways
  -> Graph
  -> Dijkstra.findShortestPath(graph, startId, endId, mode)
  -> Dijkstra.Path (ordered IDs, real meters, weighted cost)
  -> DashboardController resolves IDs to map MapNodes
  -> MapCanvas.setRoute(...) and routeResult.setText(...)
```

In more detail:

1. `onFindRoute()` resolves a start and end ID from the selectors or the stored map
   click IDs. Missing endpoints, an uninitialized map, or an unavailable SQLite
   connection are handled before a route is drawn.
2. The dashboard calls `RouteServices.findGraphRoute()` with `WALKING`. This is a
   direct graph-node route, which is why a clicked junction can be an endpoint.
3. `RouteServices.findGraphRoute()` queries all rows from SQLite's `nodes` table
   and registers each node's ID, display name, and `pass_through` property in a
   fresh `Graph`.
4. The service queries each `pathways` row. It builds an `Edge` with the row's
   source ID, destination ID, distance in meters, and `RoadType`; it adds that
   directed edge and a second edge with its endpoints reversed. Thus a CSV
   connection is traversable in both directions in this campus route graph even
   though `Graph.addDirectedEdge()` itself remains a directed operation.
5. `RouteServices` calls
   `new Dijkstra().findShortestPath(graph, startId, endId, mode)` and returns the
   resulting `Dijkstra.Path`.
6. If the returned path is unreachable, the controller clears the old highlighted
   route and reports that no route exists. If reachable, it translates every
   `Path.nodeIds()` entry through the map lookup. A missing map node is reported as
   a display-data error.
7. On success, the controller calls `map.setRoute(mapRoute)`. The canvas redraws
   with route linework and endpoint markers. The result label displays start name,
   destination name, real traveled distance formatted to one decimal meter, and
   the readable `name -> name -> ...` route.

Database exceptions and runtime failures are surfaced in the route result label,
and the highlighted route is cleared on failure so a previous successful route
cannot be mistaken for the current result. The connection label separately
communicates whether the campus CSV data was loaded into SQLite.

### 7. What `Dijkstra.findShortestPath()` does

`Dijkstra` operates only on the `Graph` it receives. It does not know about JavaFX,
FXML, `MapCanvas`, screen coordinates, or labels. The controller/service boundary
therefore has a simple contract: give it a graph and endpoint IDs, receive an
ordered path and metrics.

The method's important steps are:

1. It rejects null graph/endpoint/mode arguments and returns an unreachable path
   when either endpoint ID is absent from the graph.
2. If source and destination IDs are identical, it returns a one-node path with
   zero real distance and zero weighted cost.
3. It initializes a best known weighted cost for every node to infinity, sets the
   source cost to zero, initializes real distances similarly, and creates a
   predecessor map for reconstructing the path.
4. A priority queue orders pending candidates by accumulated weighted cost, then
   node ID for deterministic ordering when costs tie. Each time a node is relaxed
   with a better cost, a new queue candidate is added.
5. When a candidate is removed, stale candidates whose cost no longer equals the
   best recorded cost are ignored. Reaching the destination ends the search because
   the queue removes candidates in nondecreasing cost order.
6. A node with `pass_through=false` may be a route endpoint, but after arrival it
   is not expanded as an intermediate node. The source is specially allowed to
   expand even if its own flag is false.
7. For each outgoing edge, the algorithm skips a null distance. Otherwise it
   computes candidate weighted cost, compares it with the destination node's
   current best cost, and on improvement records both the predecessor and the
   cumulative real meters.
8. If the destination remains at infinite cost, the method returns
   `Path.unreachable()`. Otherwise it follows predecessor IDs backward from the
   destination to the source, reverses that list, and returns it in travel order.

The algorithm relies on nonnegative edge distances (validated by the `Edge`
record). Dijkstra is appropriate for this nonnegative-weight graph; it is not a
negative-weight shortest-path algorithm.

### 8. Road types, travel modes, and distance reporting

The algorithm maintains a **routing cost** and a separate **real distance**.
`Dijkstra.Path` contains:

- `nodeIds`: ordered IDs from source to destination, inclusive;
- `realDistanceMeters`: the sum of the stored physical edge distances along the
  selected path;
- `weightedCost`: the sum of the per-mode adjusted edge costs used to choose that
  path.

The mode multipliers are declared centrally in `Dijkstra`:

| Road type | Walking multiplier | Vehicle multiplier |
| --- | ---: | ---: |
| `PATHWAY` | 1.0 | 3.0 |
| `BOTH` | 1.0 | 1.0 |
| `ROAD` | 1.5 | 1.0 |

For each edge, candidate cost is `edge distance * multiplier`. Walking therefore
penalizes `ROAD` edges, while vehicle routing penalizes `PATHWAY` edges. These
multipliers can make the chosen path differ from the route with the least raw
meters. The returned real distance still sums the original meter values and is
what the current dashboard displays. The weighted cost affects route selection,
but the current FXML dashboard does not display it.

The dashboard's `onFindRoute()` explicitly passes `Dijkstra.Mode.WALKING`; it does
not currently expose a mode selector. The separate `Main.java` UI does contain
Walking/Vehicle toggles and displays both real distance and weighted cost, but that
is a different launcher/UI implementation.

`Edge` can represent a null distance and has a `weight()` helper that returns a
temporary fallback. However, the active `Dijkstra` loop reads `edge.distance()`
and skips the edge when it is null; it does not call `weight()`. Therefore a
missing-distance connection is unavailable to the active graph route rather than
being assigned a fallback cost. A stored distance of zero is not null and remains
a valid zero-cost edge.

### 9. `Dijkstra.Path` result handling

`Path` defensively copies its node ID list. `isReachable()` is true when that list
is nonempty. `Path.unreachable()` uses an empty list and positive infinity for
both metrics, so callers should test reachability before iterating or formatting
the path.

The dashboard uses `isReachable()` to choose the no-route display. The source-equals-
destination case is reachable and contains exactly one node; its map route has no
line segment, but the same node is marked as both endpoints and the displayed
distance is zero.

The UI treats route calculation and route rendering as separate steps:

- A reachable Dijkstra path means the database graph connected the endpoint IDs.
- A renderable path additionally requires every ID to be present in
  `mapNodes`.
- Failure in the second condition is not reported as “no route”; it is reported as
  missing map data, because the graph found a path but the canvas cannot place all
  of its vertices.

### 10. MapCanvas rendering contract

`MapCanvas` accepts input and output data through its public API:

- `setMapData(nodes, roads, buildings)` supplies drawable content and resets the
  camera's one-time fit state.
- `setOnNodeClicked(handler)` connects map hit testing to the dashboard controller.
- `setStartNode(node)` and `setEndNode(node)` update the endpoint markers.
- `setRoute(nodes)` stores the ordered path nodes and redraws.
- `clearSelection()` removes both endpoint markers and route while preserving the
  current camera view.

During drawing, map world coordinates are transformed using
`screen = world * scale + offset`. The canvas fits all map nodes/building corners
into its available area after padding, then paints its background, roads,
building footprints, route, nodes/labels, and endpoint markers. Roads and route
segments use endpoint coordinates; the algorithm's weights do not determine their
on-screen thickness. Zooming or panning only changes the camera transform and
triggers a redraw; it never mutates the graph or reruns Dijkstra.

This contract explains the ID conversion after routing: Dijkstra returns graph
identifiers, not drawing objects. The controller maps each ID back to its
`MapNode` before calling `setRoute()`, leaving rendering responsibilities inside
the canvas and algorithm responsibilities inside the routing package.

### 11. Algorithm menu versus the running route algorithm

The Dashboard sidebar's Dijkstra item is a navigation action to
`/fxml/DijkstraAlgo.fxml`. It does not itself call `Dijkstra` or visualize the
priority queue. The operational shortest-path calculation occurs from the
dashboard's Find shortest route action (or the second map-node click), through
`DashboardController` and `RouteServices`.

The Dijkstra information view currently contains explanatory labels pointing users
back to the dashboard for route selection. BFS and DFS entries are also separate
FXML navigation destinations. Their presence in the sidebar should not be read as
proof that those menu pages run the dashboard's Dijkstra route or that those
algorithm implementations are connected to the same route form.

`DijkstraAlgo.fxml` currently has a raw `//this is the default screen` line before
its XML declaration. That is not an XML comment; the file may fail to load when the
Dijkstra menu item tries to navigate to it. This FXML loading issue is separate
from the working dashboard route call path described above.

### 12. Current behavior and boundaries

- The FXML dashboard's route mode is Walking only.
- Map clicks choose graph nodes by proximity to node centers; clicking an arbitrary
  point on a building polygon does not select that building unless it is within the
  node hit radius.
- A successful route result shows its intermediate node names/IDs as well as its
  endpoints. Map junctions without friendly names display their node IDs.
- The database graph is rebuilt from SQLite for each `findGraphRoute()` call. This
  keeps routing tied to the latest loaded DB contents, at the cost of querying and
  rebuilding graph state for each route request.
- `MapLoader` and `CampusDataLoader` are separate parsing paths. Keep IDs,
  positions, and pathway endpoints consistent across the CSV resources or route
  calculation and visual output can disagree.
- The canvas-specific `DemoRouter` remains in the source tree for the older
  `MainController` path. It operates on `Road` objects from `MapLoader`; it is not
  the class called by the active dashboard's `onFindRoute()`.

## Work log: sidebar button feedback and test output (2026-12-02)

- Sidebar buttons appeared to disappear on hover/press because the hover and
  pressed rules used undefined `-app-hover`; the hover rule also changed the text
  to white. The base rule's misspelled `-fx-backround-color` was left unchanged:
  correcting it to `-fx-background-color: transparent` made the normal button
  backgrounds transparent and caused a visual regression.
- The current CSS change preserves the normal button styling and changes only the
  hover background to `#3d8bff` and the pressed background to `#2f76c7`, with white
  text in both states. The dashboard/map background rules were not changed.
- `mvn -DskipTests package` succeeded. A `mvn test` run completed with 9 tests:
  all 3 `DijkstraTest` cases passed, while `CampusDataLoaderTest` had 3 errors
  because `MAIN-ENT` was unknown and 1 route-expectation failure (expected
  `[GYM, J1, J2, ENGR-G, R3, R2, R1, P1, GH, CAN]`, actual
  `[GYM, J1, R5, ZONTA, KIOSK, P3, P2, P1, GH, CAN]`). These failures are in
  routing data/test expectations and are separate from the CSS change. Maven also
  printed non-fatal OpenJFX effective-model warnings.

## Work log: dashboard dropdown selection (2026-12-02)

- The current-location and destination controls are editable `ComboBox<Building>`
  controls. Their original search logic rebuilt the ComboBox item list with
  `setAll()` while filtering and when the value changed, and also copied popup
  `selectedItem` changes into the editor asynchronously. Popup highlighting is
  not the same as committing a selection; these updates could disrupt a mouse
  selection.
- An initial smaller change to the value/action listeners did not fix the issue
  and was reverted. The final implementation keeps a stable `FilteredList` for
  each ComboBox and changes its predicate for name/ID prefix search instead of
  replacing the popup items. Opening an already-selected dropdown shows all
  options; hiding it restores the unfiltered list.
- The final implementation removes the asynchronous highlighted-row-to-editor
  update and the custom action, shown, and ComboBox mouse-click handlers. A
  primary mouse release on a non-empty popup cell now explicitly selects the
  `Building`, updates the editor text and remembered selection under the editor
  update guard, and hides the popup. This prevents that programmatic text update
  from being treated as typed search input and reopening the popup. Exact typed
  IDs/names can still be committed with Enter or when leaving the editor.
- Validation: the VS Code Problems check reported no errors and `git diff --check`
  passed. The compiled controller class timestamp matched the edited source. No
  live UI click test or Maven test run was performed for this dropdown change.

## Work log: route dropdown click follow-up (2026-12-02)

- Reapplied the stable `FilteredList` and popup-cell mouse-release selection to
  the dashboard dropdowns while preserving inline invalid-location messages.
- `mvn -q -DskipTests package` and `mvn -q -Dtest=SearchTest test` passed. A live
  UI click test was not available.