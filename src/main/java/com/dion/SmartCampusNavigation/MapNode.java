package com.dion.SmartCampusNavigation;

/**
 * A location or intersection. x/y are WORLD coordinates (not screen pixels).
 *
 * passThrough = false means a route may START or END here but must not go THROUGH it
 * (Gate, Canteen, Chapel, Gym, ...). It comes from the pass_through column of nodes.csv.
 */
public record MapNode(String id, String name, double x, double y, boolean passThrough) {

    /** Old 4-argument form, so any existing code that builds a MapNode keeps compiling. */
    public MapNode(String id, String name, double x, double y) {
        this(id, name, x, y, true);
    }
}