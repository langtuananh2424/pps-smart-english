package com.pps.smartenglish.placement.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
class PlacementScales {
    private final Map<String, PlacementScale> scales = new HashMap<>();

    PlacementScales(List<PlacementScale> all) {
        for (PlacementScale scale : all) {
            if (scales.putIfAbsent(scale.kind(), scale) != null) {
                throw new IllegalStateException("Duplicate placement scale: " + scale.kind());
            }
        }
    }

    PlacementScale require(String kind) {
        var scale = scales.get(kind);
        if (scale == null) {
            throw new IllegalArgumentException("Unknown placement kind: " + kind);
        }
        return scale;
    }
}
