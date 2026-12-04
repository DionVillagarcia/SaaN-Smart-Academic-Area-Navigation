package com.dion.SmartCampusNavigation.controller;

import com.dion.SmartCampusNavigation.model.Building;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class DashboardControllerTest {

    @Test
    public void suggestsClosestBuildingForSmallTypo() {
        List<Building> buildings = List.of(
                new Building("BLDG-A", "Building A"),
                new Building("CAN", "Canteen"));

        assertEquals("Building A",
                DashboardController.suggestedBuildingName("Buildang A", buildings));
    }

    @Test
    public void doesNotSuggestForExactOrUnrelatedInput() {
        List<Building> buildings = List.of(new Building("BLDG-A", "Building A"));

        assertNull(DashboardController.suggestedBuildingName("Building A", buildings));
        assertNull(DashboardController.suggestedBuildingName("Unknown Place", buildings));
    }

    @Test
    public void suggestsBuildingWhenTypoMatchesOneOfItsWords() {
        List<Building> buildings = List.of(new Building("GH", "Guard House"));

        assertEquals("Guard House",
                DashboardController.suggestedBuildingName("guatd", buildings));
        assertNull(DashboardController.suggestedBuildingName("guard", buildings));
    }

    @Test
    public void suggestsGymnasiumForTypoInItsShortName() {
        List<Building> buildings = List.of(new Building("GYM", "Gymnasium Building"));

        assertEquals("Gymnasium Building",
                DashboardController.suggestedBuildingName("Gyn", buildings));
    }
}
