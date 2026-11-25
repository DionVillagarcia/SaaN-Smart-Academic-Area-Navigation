package com.dion.SmartCampusNavigation;

/** A location or intersection. x/y are WORLD coordinates (not screen pixels). */
public record MapNode(String id, String name, double x, double y) {
}
