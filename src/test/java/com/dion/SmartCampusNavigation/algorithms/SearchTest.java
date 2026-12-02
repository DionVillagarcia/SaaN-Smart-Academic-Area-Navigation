package com.dion.SmartCampusNavigation.algorithms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.List;
import org.junit.Test;

public class SearchTest {
    @Test
    public void suggestsClosestLocationForMisspelledInput() {
        assertEquals("Building A",
                Search.suggestLocation("Buildang A", List.of("Building A", "Building B")));
    }

    @Test
    public void doesNotSuggestUnrelatedLocation() {
        assertNull(Search.suggestLocation("Library", List.of("Building A", "Building B")));
    }
}
