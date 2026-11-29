package com.dion.SmartCampusNavigation.algorithms;

import java.io.BufferedReader;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.IOException;
import java.util.*;

/**
 * Sorting: sort campus places by CATEGORY, then alphabetically by name.
 *
 * Category order: Road, Pathway, Room, Building, Office.
 *
 * Algorithm: MERGE SORT
 *  - O(n log n) in the best, average AND worst case
 *  - stable: places with the same category and name keep their original (CSV) order
 */
public class Sort {

    /** Category order is the order of this list. */
    public enum Category {
        ROAD("Road"),
        PATHWAY("Pathway"),
        ROOM("Room"),
        BUILDING("Building"),
        OFFICE("Office");

        public final String label;

        Category(String label) {
            this.label = label;
        }
    }

    /** One item to sort. */
    public static class Place {
        public final Category category;
        public final String name;
        public final String detail;   // location ID, building ID, or road type

        public Place(Category category, String name, String detail) {
            this.category = category;
            this.name = name;
            this.detail = detail;
        }
    }

    // ---------- Data (same variable names as DFS) ----------

    private static final Map<String, String> buildingNames = new LinkedHashMap<>(); // building ID -> name
    private static final List<String[]> rooms = new ArrayList<>();    // {location ID, building ID, location name}
    private static final List<String[]> pathways = new ArrayList<>(); // {from, to, road_type}

    public static void main(String[] args) {

        try (Scanner scanner = new Scanner(System.in)) {

            loadBuildings();
            loadLocations();
            loadPathways();

            System.out.println("===== CAMPUS PLACES BY CATEGORY =====");

            Category chosen = askCategory(scanner);

            Place[] sorted = sortByCategory(collectPlaces());

            printPlaces(sorted, chosen);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /** Shows the menu and keeps asking until the user picks a valid category. */
    private static Category askCategory(Scanner scanner) {

        Category[] categories = Category.values();

        while (true) {

            System.out.println("\nChoose a category:");

            for (int i = 0; i < categories.length; i++) {
                System.out.println("  " + (i + 1) + ". " + categories[i].name());
            }

            System.out.print("Enter a number or a name: ");

            String input = scanner.nextLine().trim().toUpperCase();

            for (int i = 0; i < categories.length; i++) {
                if (input.equals(String.valueOf(i + 1)) || input.equals(categories[i].name())) {
                    return categories[i];
                }
            }

            System.out.println("Invalid choice. Please pick ROAD, PATHWAY, ROOM, BUILDING or OFFICE.");
        }
    }

    // ---------- Public API (call this from the controller/services) ----------

    /** Sorts by category (Road, Pathway, Room, Building, Office), then by name A-Z. */
    public static Place[] sortByCategory(List<Place> places) {

        Place[] result = places.toArray(new Place[0]);

        mergeSort(result);

        return result;
    }

    // ---------- Merge sort ----------

    private static int compare(Place a, Place b) {

        int byCategory = a.category.compareTo(b.category); // enum order = category order

        if (byCategory != 0) {
            return byCategory;
        }

        return a.name.compareToIgnoreCase(b.name);
    }

    private static void mergeSort(Place[] a) {

        if (a.length < 2) {
            return;
        }

        int mid = a.length / 2;

        Place[] left = Arrays.copyOfRange(a, 0, mid);
        Place[] right = Arrays.copyOfRange(a, mid, a.length);

        mergeSort(left);
        mergeSort(right);

        int i = 0, j = 0, k = 0;

        while (i < left.length && j < right.length) {
            // "<= 0" (not "< 0") keeps equal items in their original order = stable
            if (compare(left[i], right[j]) <= 0) {
                a[k++] = left[i++];
            } else {
                a[k++] = right[j++];
            }
        }

        while (i < left.length)  a[k++] = left[i++];
        while (j < right.length) a[k++] = right[j++];
    }

    // ---------- Building the list of places ----------

    /**
     * Rules:
     *  - Building: every building from building.csv
     *  - Room / Office: from locations.csv; a name containing "office" is an Office, otherwise a Room.
     *  - Road / Pathway: from pathways.csv road_type. "both" counts as a Road AND a Pathway.
     */
    private static List<Place> collectPlaces() {

        List<Place> places = new ArrayList<>();

        for (Map.Entry<String, String> e : buildingNames.entrySet()) {
            places.add(new Place(Category.BUILDING, e.getValue(), e.getKey()));
        }

        for (String[] room : rooms) {

            Category category = room[2].toLowerCase().contains("office")
                    ? Category.OFFICE
                    : Category.ROOM;

            String building = buildingNames.getOrDefault(room[1], room[1]);

            places.add(new Place(category, room[2] + " (" + building + ")", room[0]));
        }

        for (String[] path : pathways) {

            String name = path[0] + " - " + path[1];
            String type = path[2].toLowerCase();

            if (type.equals("road") || type.equals("both")) {
                places.add(new Place(Category.ROAD, name, type));
            }

            if (type.equals("pathway") || type.equals("both")) {
                places.add(new Place(Category.PATHWAY, name, type));
            }
        }

        return places;
    }

    private static void printPlaces(Place[] sorted, Category only) {

        System.out.println("\n===== " + only.label.toUpperCase() + " =====");

        int count = 0;

        for (Place p : sorted) {

            if (p.category != only) {
                continue;
            }

            count++;

            System.out.printf("%3d. %-62s %s%n", count, p.name, p.detail);
        }

        System.out.println("\nTotal: " + count);
    }

    // ---------- Loading the CSV files ----------

    private static BufferedReader getReader(String fileName)
            throws FileNotFoundException {

        String path = "../resources/data/" + fileName;

        return new BufferedReader(new FileReader(path));
    }

    private static void loadBuildings() throws IOException {

        BufferedReader br = getReader("building.csv");

        br.readLine(); // skip header

        String line;

        while ((line = br.readLine()) != null) {

            // columns: building_id, building_name
            String[] parts = line.split(",");

            if (parts.length < 2) {
                continue;
            }

            buildingNames.put(parts[0].trim().toUpperCase(), parts[1].trim());
        }

        br.close();
    }

    private static void loadLocations() throws IOException {

        BufferedReader br = getReader("locations.csv");

        br.readLine(); // skip header

        String line;

        while ((line = br.readLine()) != null) {

            // columns: location_id, building_id, floor, room, location_name
            String[] parts = line.split(",");

            if (parts.length < 5) {
                continue;
            }

            rooms.add(new String[] {
                    parts[0].trim().toUpperCase(),
                    parts[1].trim().toUpperCase(),
                    parts[4].trim()
            });
        }

        br.close();
    }

    private static void loadPathways() throws IOException {

        BufferedReader br = getReader("pathways.csv");

        br.readLine(); // skip header

        String line;

        while ((line = br.readLine()) != null) {

            // columns: from, to, distance_m, road_type  (distance_m is not used here)
            String[] parts = line.split(",");

            if (parts.length < 4) {
                continue;
            }

            pathways.add(new String[] {
                    parts[0].trim().toUpperCase(),
                    parts[1].trim().toUpperCase(),
                    parts[3].trim()
            });
        }

        br.close();
    }
}