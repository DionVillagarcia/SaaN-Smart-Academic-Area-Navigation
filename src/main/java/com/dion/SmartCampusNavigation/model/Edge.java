package com.dion.SmartCampusNavigation.model;

/** A pathway between two buildings. Distance is in meters. */
public class Edge {
    private final String from;
    private final String to;
    private final double distance;

    public Edge(String from, String to, double distance) {
        this.from = from;
        this.to = to;
        this.distance = distance;
    }

    public String getFrom()      { return from; }
    public String getTo()        { return to; }
    public double getDistance()  { return distance; }

    @Override
    public String toString() { return from + " -> " + to + " (" + distance + "m)"; }
}