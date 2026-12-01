package com.dion.SmartCampusNavigation;

import java.util.List;

/** A building footprint. corners are {x, y} pairs in WORLD coordinates, in drawing order. */
public record Building(String name, List<double[]> corners) {
}