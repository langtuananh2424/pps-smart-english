package com.pps.smartenglish.placement.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class PlacementScalesTest {
    @Test
    void registrySelectsInjectedStrategyByKind() {
        var ielts = scale("IELTS");
        var cefr = scale("CEFR");
        var registry = new PlacementScales(List.of(ielts, cefr));
        assertSame(ielts, registry.require("IELTS"));
        assertSame(cefr, registry.require("CEFR"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> registry.require("UNKNOWN")).getMessage().contains("UNKNOWN"));
        assertThrows(IllegalArgumentException.class, () -> registry.require(null));
    }

    @Test
    void duplicateRegistrationFailsClearly() {
        var error = assertThrows(IllegalStateException.class,
                () -> new PlacementScales(List.of(scale("CEFR"), scale("CEFR"))));
        assertTrue(error.getMessage().contains("CEFR"));
    }

    private PlacementScale scale(String kind) {
        var mock = mock(PlacementScale.class);
        when(mock.kind()).thenReturn(kind);
        return mock;
    }
}
