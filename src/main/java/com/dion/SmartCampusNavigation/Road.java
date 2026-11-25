package com.dion.SmartCampusNavigation;

/** A road between two nodes. distance is the edge weight used by Dijkstra. */
public record Road(MapNode from, MapNode to, double distance) {
}