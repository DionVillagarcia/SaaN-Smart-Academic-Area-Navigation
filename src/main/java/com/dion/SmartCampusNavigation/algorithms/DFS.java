package com.dion.SmartCampusNavigation.algorithms;

import java.io.BufferedReader;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.IOException;
import java.util.*;

public class DFS {

    private static final Map<String, List<String>> graph = new HashMap<>();
    private static final Map<String, String> roomToBuilding = new HashMap<>();
    private static final Set<String> buildings = new HashSet<>();

    // Nodes a route may NOT travel through (pass_through = false in nodes.csv).
    // A route can still start or end at them (e.g. a building), just not cross them.
    private static final Set<String> noPassThrough = new HashSet<>();

    // Names, so users can type "Engineering Building" instead of "BLDG-ENGR"
    private static final Map<String, String> buildingNames = new LinkedHashMap<>(); // building ID -> name
    private static final Map<String, String> roomNames = new LinkedHashMap<>();     // location ID -> name

    public static void main(String[] args) {

        try {
            System.out.println(System.getProperty("user.dir"));

            loadBuildings();
            loadLocations();
            loadNodes();
            loadPathways();

            Scanner scanner = new Scanner(System.in);

            System.out.println("===== CAMPUS NAVIGATION (DFS) =====");
            System.out.println("You can type an ID (BLDG-A, BLDG-A-A101) or a name (Building A, Chapel).");

            // Current location; Enter = main entrance
            System.out.print("\nYour current location (Enter for MAIN-ENT): ");

            String startInput = scanner.nextLine().trim().toUpperCase();

            String start;

            if (startInput.isEmpty()) {
                start = "MAIN-ENT";
            } else {
                start = resolveBuilding(startInput, scanner);

                if (start == null) {
                    System.out.println("Current location not found.");
                    return;
                }
            }

            // Destination
            System.out.print("Your destination: ");

            String destinationInput = scanner.nextLine().trim().toUpperCase();

            String destination = resolveBuilding(destinationInput, scanner);

            if (destination == null) {
                System.out.println("Building or location not found.");
                return;
            }

            if (start.equals(destination)) {
                System.out.println("You are already in the destination building.");
                return;
            }

            List<String> path = findPath(start, destination);

            if (path.isEmpty()) {
                System.out.println("No route found.");
                return;
            }

            System.out.println("\nFrom: " + describe(start));
            System.out.println("To:   " + describe(destination));
            System.out.println("\nDFS Route (a valid route, not necessarily the shortest):");
            System.out.println(String.join(" -> ", path));

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static BufferedReader getReader(String fileName)
            throws FileNotFoundException {

        String path = "../resources/data/" + fileName;

        return new BufferedReader(new FileReader(path));
    }

    private static void loadPathways() throws IOException {

        BufferedReader br = getReader("pathways.csv");

        br.readLine(); // skip header

        String line;

        while ((line = br.readLine()) != null) {

            // columns: from, to, distance_m, road_type
            // DFS only needs "from" and "to"; distance_m and road_type are ignored.
            String[] parts = line.split(",");

            if (parts.length < 2) {
                continue;
            }

            String from = parts[0].trim().toUpperCase();
            String to = parts[1].trim().toUpperCase();

            // each pathway is listed once in the CSV, so add it in both directions
            addEdge(from, to);
            addEdge(to, from);
        }

        br.close();
    }

    private static void addEdge(String from, String to) {

        List<String> neighbors = graph.computeIfAbsent(from, k -> new ArrayList<>());

        if (!neighbors.contains(to)) {
            neighbors.add(to);
        }
    }

    private static void loadNodes() throws IOException {

        BufferedReader br = getReader("nodes.csv");

        br.readLine(); // skip header

        String line;

        while ((line = br.readLine()) != null) {

            // columns: node_id, node_name, pass_through
            String[] parts = line.split(",");

            if (parts.length < 3) {
                continue;
            }

            if (parts[2].trim().equalsIgnoreCase("false")) {
                noPassThrough.add(parts[0].trim().toUpperCase());
            }
        }

        br.close();
    }

    private static void loadLocations() throws IOException {

        BufferedReader br = getReader("locations.csv");

        br.readLine(); // skip header

        String line;

        while ((line = br.readLine()) != null) {

            String[] parts = line.split(",");

            if (parts.length < 2) {
                continue;
            }

            String locationId = parts[0].trim().toUpperCase();
            String buildingId = parts[1].trim().toUpperCase();

            roomToBuilding.put(locationId, buildingId);

            // columns: location_id, building_id, floor, room, location_name
            if (parts.length > 4) {
                roomNames.put(locationId, parts[4].trim());
            }
        }

        br.close();
    }

    private static void loadBuildings() throws IOException {

        BufferedReader br = getReader("building.csv");

        br.readLine(); // skip header

        String line;

        while ((line = br.readLine()) != null) {

            String[] parts = line.split(",");

            if (parts.length < 1) {
                continue;
            }

            String buildingId = parts[0].trim().toUpperCase();

            buildings.add(buildingId);

            // columns: building_id, building_name
            if (parts.length > 1) {
                buildingNames.put(buildingId, parts[1].trim());
            }
        }

        br.close();
    }

    /** ID only: building ID or location ID -> building ID (null if not found). */
    private static String getDestinationBuilding(String input) {

        if (buildings.contains(input)) {
            return input;
        }

        if (roomToBuilding.containsKey(input)) {
            return roomToBuilding.get(input);
        }

        return null;
    }

    /**
     * Accepts an ID or a name and returns a building ID (null if nothing matches).
     * Order: 1) exact ID  2) exact building name  3) exact room name  4) partial name.
     * If a name matches several buildings (e.g. "Classroom"), the user picks one.
     */
    private static String resolveBuilding(String input, Scanner scanner) {

        String byId = getDestinationBuilding(input);

        if (byId != null) {
            return byId;
        }

        for (Map.Entry<String, String> e : buildingNames.entrySet()) {
            if (e.getValue().equalsIgnoreCase(input)) {
                return e.getKey();
            }
        }

        Map<String, Integer> matches = findByName(input, true);

        if (matches.isEmpty()) {
            matches = findByName(input, false);
        }

        if (matches.isEmpty()) {
            return null;
        }

        if (matches.size() == 1) {
            return matches.keySet().iterator().next();
        }

        return chooseBuilding(input, matches, scanner);
    }

    /** Returns building ID -> number of matching rooms (0 if only the building name matched). */
    private static Map<String, Integer> findByName(String keyword, boolean exact) {

        String key = keyword.toUpperCase();
        Map<String, Integer> matches = new LinkedHashMap<>();

        if (!exact) {
            for (Map.Entry<String, String> e : buildingNames.entrySet()) {
                if (e.getValue().toUpperCase().contains(key)) {
                    matches.merge(e.getKey(), 0, Integer::sum);
                }
            }
        }

        for (Map.Entry<String, String> e : roomNames.entrySet()) {

            String name = e.getValue().toUpperCase();
            boolean hit = exact ? name.equals(key) : name.contains(key);

            if (hit) {
                matches.merge(roomToBuilding.get(e.getKey()), 1, Integer::sum);
            }
        }

        return matches;
    }

    private static String chooseBuilding(
            String input,
            Map<String, Integer> matches,
            Scanner scanner) {

        List<String> ids = new ArrayList<>(matches.keySet());

        System.out.println("\"" + input + "\" matches more than one place:");

        for (int i = 0; i < ids.size(); i++) {

            String id = ids.get(i);
            int rooms = matches.get(id);

            System.out.println("  " + (i + 1) + ". " + buildingNames.get(id) + " (" + id + ")"
                    + (rooms > 0 ? " - " + rooms + " matching room(s)" : ""));
        }

        System.out.print("Choose a number (0 to cancel): ");

        try {
            int choice = Integer.parseInt(scanner.nextLine().trim());

            if (choice >= 1 && choice <= ids.size()) {
                return ids.get(choice - 1);
            }
        } catch (NumberFormatException e) {
            // not a number: treated as cancel
        }

        return null;
    }

    private static String describe(String buildingId) {

        String name = buildingNames.get(buildingId);

        return name == null ? buildingId : name + " (" + buildingId + ")";
    }

    /**
     * Iterative Depth-First Search (uses a Stack).
     * Returns a valid route from start to destination, or an empty list if none exists.
     * DFS goes as deep as possible first, so the route is NOT guaranteed to be the shortest.
     */
    public static List<String> findPath(
            String start,
            String destination) {

        Stack<String> stack = new Stack<>();
        Set<String> visited = new HashSet<>();
        Map<String, String> parent = new HashMap<>();

        stack.push(start);

        while (!stack.isEmpty()) {

            String current = stack.pop();

            if (visited.contains(current)) {
                continue;
            }

            visited.add(current);

            if (current.equals(destination)) {
                break;
            }

            // do not route THROUGH nodes marked pass_through = false
            // (the start node is the only exception: you can leave from it)
            if (!current.equals(start) && noPassThrough.contains(current)) {
                continue;
            }

            for (String neighbor :
                    graph.getOrDefault(
                            current,
                            Collections.emptyList())) {

                if (!visited.contains(neighbor)) {

                    // overwritten on purpose: the latest push is the copy popped first
                    parent.put(neighbor, current);
                    stack.push(neighbor);
                }
            }
        }

        if (!visited.contains(destination)) {
            return Collections.emptyList();
        }

        List<String> path = new ArrayList<>();

        String current = destination;

        while (current != null) {
            path.add(current);
            current = parent.get(current);
        }

        Collections.reverse(path);

        return path;
    }
}