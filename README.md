# Smart Campus Navigation

## Campus data and routes

Campus records are stored in the CSV files under `src/main/resources/data` and
loaded into SQLite by `CampusDataLoader`. `pathways.csv` stores one undirected
edge per row using `from,to,distance_m,road_type`. Distances are real meters;
blank distances are excluded from routing. `nodes.csv` contains the graph node
names and the editable `pass_through` setting.

`RouteServices.findRoute` accepts building IDs or location IDs from
`locations.csv`; location IDs are resolved to their containing building before
routing. Dijkstra traverses the full graph, but intermediate map nodes are not
valid user-facing endpoints. Results include real meters separately from
weighted cost and support Walking and Vehicle modes. Edges are two-way; the
service adds the reverse edge when it loads the CSV.
The loader uses `jdbc:sqlite:campus.db` by default; override it with the
`campus.db.url` system property if needed.

Walking multipliers are `pathway=1`, `both=1`, `road=1.5`. Vehicle multipliers
are `road=1`, `both=1`, `pathway=3`; these are defined in `Dijkstra`. Nodes with
`pass_through=false` may be route endpoints but cannot be intermediate stops.

The JavaFX screen provides Walking/Vehicle toggles, From/To selectors, a Find
route button, and a Location Directory. Selectable route choices are buildings
and locations from `locations.csv`; locations resolve to their containing
building for navigation. The directory searches the CSV-loaded location data
and shows each result's building, floor, and room. Pathway, road, and junction
nodes remain internal to the routing graph and are not selectable or shown in
the user-facing building route. The screen also displays traveled distance in
meters, weighted cost, and any edges with missing distances. The project does
not currently draw a campus map to highlight.

Run the tests to verify CSV loading, both route modes, pass-through rules,
missing distances, and the measured route totals:

```sh
mvn test
```

Launch the JavaFX screen to try it manually:

```sh
mvn javafx:run
```

The From/To dropdowns include buildings and CSV locations, not internal map
points such as `P1`, `R1`, or `J2`.