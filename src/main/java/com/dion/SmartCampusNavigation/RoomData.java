package com.dion.SmartCampusNavigation;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Loads the rooms (the children of each building) from the rooms CSV in src/main/resources/data/:
 *
 *   location_id, building_id, floor, room, location_name
 *
 * It looks for data/locations.csv first, then data/location.csv, and uses the first one whose header
 * has a building_id column, so it never mixes up with an old x,y junction file of the same name.
 */
public final class RoomData {

    public record Room(String id, String buildingId, String floor, String room, String name) {

        /** Short text for the little circle: the room code (A101), or the name if it has no code. */
        public String label() {
            return room.isEmpty() ? name : room;
        }
    }

    private RoomData() { }

    public static List<Room> load() {
        for (String resource : new String[]{"/data/locations.csv", "/data/location.csv"}) {
            List<Room> rooms = tryLoad(resource);
            if (rooms != null) {
                return rooms;
            }
        }
        System.err.println("RoomData: no rooms file found (data/locations.csv or data/location.csv with a building_id column)");
        return List.of();
    }

    private static List<Room> tryLoad(String resource) {
        try (InputStream in = RoomData.class.getResourceAsStream(resource)) {
            if (in == null) {
                return null;
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line = reader.readLine();
            if (line == null) {
                return null;
            }
            String[] header = line.replace("﻿", "").trim().toLowerCase(Locale.ROOT).split(",", -1);
            int id = indexOf(header, "location_id");
            int bld = indexOf(header, "building_id");
            int floor = indexOf(header, "floor");
            int room = indexOf(header, "room");
            int name = indexOf(header, "location_name");
            if (id < 0 || bld < 0) {
                return null;   // not the rooms file
            }
            List<Room> rooms = new ArrayList<>();
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                String[] c = line.split(",", -1);
                rooms.add(new Room(cell(c, id), cell(c, bld), cell(c, floor), cell(c, room), cell(c, name)));
            }
            return rooms;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int indexOf(String[] header, String name) {
        for (int i = 0; i < header.length; i++) {
            if (header[i].trim().equals(name)) {
                return i;
            }
        }
        return -1;
    }

    private static String cell(String[] c, int i) {
        return i >= 0 && i < c.length ? c[i].trim() : "";
    }
}