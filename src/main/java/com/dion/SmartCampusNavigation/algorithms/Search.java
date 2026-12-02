
package com.dion.SmartCampusNavigation.algorithms;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

//cd C:\Users\taesang\Documents\Projects\SaaN-Smart-Academic-Area-Navigation\src\main\java
//javac com\dion\SmartCampusNavigation\algorithms\Search.java
//java com.dion.SmartCampusNavigation.algorithms.Search
//this is for running the program

public class Search {

    private static final Map<String, String> buildings = new HashMap<>();
    private static final List<Location> locations = new ArrayList<>();

    private static BufferedReader getReader(String fileName)
        throws IOException {

    String path = "../resources/data/" + fileName;

    return new BufferedReader(new FileReader(path));

    
}

    
    
public static void main(String[] args) {

    try {
        loadBuildings();
        loadLocations();

        Scanner scanner = new Scanner(System.in);

        System.out.println("===== CAMPUS LOCATION SEARCH :] =====");
        System.out.print("Enter Building or Room: ");

        String input = scanner.nextLine().trim();

        if (!nodeExists(input)) {

            System.out.println("\nLocation does not exist.");

            String suggestion = suggestLocation(input);

            if (suggestion != null) {
                System.out.println("Did you mean " + suggestion + "?");

            } else {
                System.out.println("No suggestions found.");
            }

            return;
        }

        searchLocation(input);

    } catch (IOException e) {
        e.printStackTrace();
    }
}


// Finds the closest matching building or room
    



public static String suggestLocation(String input) {

    String search = input.trim().toUpperCase();

    Set<String> candidates = new LinkedHashSet<>();

    // PRIORITY 1: Find the CLOSEST building name
    String bestBuilding = null;
    int lowestBuildingDistance = Integer.MAX_VALUE;

    for (String buildingName : buildings.values()) {

        String[] inputWords = search.split("[^A-Z0-9]+");
        String[] buildingWords =
                buildingName.toUpperCase().split("[^A-Z0-9]+");

        int distance = Integer.MAX_VALUE;

        if (inputWords.length == buildingWords.length) {

            distance = 0;

            for (int i = 0; i < inputWords.length; i++) {
                distance += levenshteinDistance(
                    inputWords[i],
                    buildingWords[i]
                );
            }

        } else if (inputWords.length == 1) {

            for (String word : buildingWords) {
                if (word.length() >= 4) {
                    distance = Math.min(
                        distance,
                        levenshteinDistance(inputWords[0], word)
                    );
                }
            }
        }

        if (distance < lowestBuildingDistance) {
            lowestBuildingDistance = distance;
            bestBuilding = buildingName;
        }
    }

    // Return ONLY after checking every building
    if (bestBuilding != null && lowestBuildingDistance <= 2) {
        return bestBuilding;
    }


    // PRIORITY 2: Check exact words in location names
    for (Location loc : locations) {

        if (matchesSearchTerm(input, loc.locationName)) {
            return loc.locationName;
        }

        candidates.add(loc.locationId);
        candidates.add(loc.room);
        candidates.add(loc.locationName);
    }

    // PRIORITY 3: Check remaining candidates
    String bestMatch = null;
    int lowestDistance = Integer.MAX_VALUE;

    for (String candidate : candidates) {

        int distance = levenshteinDistance(
            search,
            candidate.toUpperCase().trim()
        );

        if (distance < lowestDistance) {
            lowestDistance = distance;
            bestMatch = candidate;
        }
    }

    if (bestMatch != null && lowestDistance <= 2) {
        return bestMatch;
    }

    return null;
}

public static String suggestLocation(String input, List<String> candidates) {
    if (input == null || input.isBlank()) {
        return null;
    }

    String search = input.trim().toUpperCase();
    String bestMatch = null;
    int lowestDistance = Integer.MAX_VALUE;

    for (String candidate : candidates) {
        if (candidate == null || candidate.isBlank()) {
            continue;
        }

        int distance = levenshteinDistance(search, candidate.trim().toUpperCase());
        if (distance < lowestDistance) {
            lowestDistance = distance;
            bestMatch = candidate;
        }
    }

    return lowestDistance <= 2 ? bestMatch : null;
}

public static boolean matchesSearchTerm(String input, String locationName) {

    String[] searchWords = input.toLowerCase()
            .split("[^a-zA-Z0-9]+");

    String[] locationWords = locationName.toLowerCase()
            .split("[^a-zA-Z0-9]+");

    for (String searchWord : searchWords) {

        if (searchWord.isEmpty()) {
            continue;
        }

        for (String locationWord : locationWords) {

            if (locationWord.equals(searchWord)) {
                return true;
            }
        }
    }

    return false;
}


public static int levenshteinDistance(String a, String b) {

    int[][] dp = new int[a.length() + 1][b.length() + 1];

    // Initialize first column
    for (int i = 0; i <= a.length(); i++) {
        dp[i][0] = i;
    }

    // Initialize first row
    for (int j = 0; j <= b.length(); j++) {
        dp[0][j] = j;
    }

    // Calculate minimum edit distance
    for (int i = 1; i <= a.length(); i++) {

        for (int j = 1; j <= b.length(); j++) {

            int cost = (a.charAt(i - 1) == b.charAt(j - 1))
                    ? 0 : 1;

            dp[i][j] = Math.min(
                Math.min(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1
                ),
                dp[i - 1][j - 1] + cost
            );
        }
    }

    return dp[a.length()][b.length()];
}


    // Loads building.csv
    private static void loadBuildings() throws IOException {

        BufferedReader br = getReader("building.csv");

        br.readLine(); // Skip header

        String line;

        while ((line = br.readLine()) != null) {

            String[] parts = line.split(",");

            if (parts.length < 2) {
                continue;
            }

            String buildingId = parts[0].trim().toUpperCase();
            String buildingName = parts[1].trim();

            buildings.put(buildingId, buildingName);
        }

        br.close();
    }

    // Loads location.csv
    private static void loadLocations() throws IOException {

        BufferedReader br = getReader("locations.csv");

        br.readLine(); // Skip header

        String line;

        while ((line = br.readLine()) != null) {

            String[] parts = line.split(",", -1);

            if (parts.length < 5) {
                continue;
            }

            String locationId = parts[0].trim().toUpperCase();
            String buildingId = parts[1].trim().toUpperCase();
            String floor = parts[2].trim();
            String room = parts[3].trim();
            String locationName = parts[4].trim();

            locations.add(new Location(
                locationId,
                buildingId,
                floor,
                room,
                locationName
            ));
        }

        br.close();
    }

    // Checks if the entered node exists
    public static boolean nodeExists(String input) {

        String search = input.trim().toUpperCase();

        // Check building ID
        if (buildings.containsKey(search)) {
            return true;
        }

        // Check building name
        for (String name : buildings.values()) {
            if (name.toUpperCase().equals(search)) {
                return true;
            }
        }

        // Check room ID, room number, or location name
        for (Location loc : locations) {

            if (loc.locationId.equals(search)
                    || loc.room.equals(search)
                    || loc.locationName.toUpperCase().equals(search)) {

                return true;
            }
        }

        return false;
    }

    // Searches and displays location information
    public static void searchLocation(String input) {

        String search = input.trim().toUpperCase();

        // Check if input is a building
        if (buildings.containsKey(search)) {

            System.out.println("\nLocation Found!");
            System.out.println("Building Name: " + buildings.get(search));
            System.out.println("Building ID: " + search);

            return;
        }

        // Check building name
        for (Map.Entry<String, String> entry : buildings.entrySet()) {

            if (entry.getValue().toUpperCase().equals(search)) {

                System.out.println("\nLocation Found!");
                System.out.println("Building Name: " + entry.getValue());
                System.out.println("Building ID: " + entry.getKey());

                return;
            }
        }

        // Search rooms and locations
        boolean found = false;

        for (Location loc : locations) {

            if (loc.locationId.equals(search)
                    || loc.room.equals(search)
                    || loc.locationName.toUpperCase().equals(search)) {

                found = true;

                System.out.println("\nLocation Found!");
                System.out.println("-------------------------");

                System.out.println("Building Name: "
                        + buildings.getOrDefault(
                            loc.buildingId,
                            "Unknown Building"
                        ));

                System.out.println("Floor: " + loc.floor);

                System.out.println("Room: " + loc.room);
                System.out.println("Location Name: " + loc.locationName);

                System.out.println("Building ID: " + loc.buildingId);
                System.out.println("Location ID: " + loc.locationId);

            }
        }

        if (!found) {
            System.out.println("Location not found.");
        }
    }

    // Location data structure
    static class Location {

        String locationId;
        String buildingId;
        String floor;
        String room;
        String locationName;

        Location(String locationId, String buildingId,
                 String floor, String room, String locationName) {

            this.locationId = locationId;
            this.buildingId = buildingId;
            this.floor = floor;
            this.room = room;
            this.locationName = locationName;
        }
    }
}
