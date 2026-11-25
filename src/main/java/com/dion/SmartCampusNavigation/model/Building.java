package com.dion.SmartCampusNavigation.model;

/** A campus building (a node in the graph). */
public class Building {
    private final String id;    // e.g. "BLDG-001"
    private final String name;  // e.g. "Guard House"

    public Building(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public String getId()   { return id; }
    public String getName() { return name; }

    @Override
    public String toString() { return id + " (" + name + ")"; }
}