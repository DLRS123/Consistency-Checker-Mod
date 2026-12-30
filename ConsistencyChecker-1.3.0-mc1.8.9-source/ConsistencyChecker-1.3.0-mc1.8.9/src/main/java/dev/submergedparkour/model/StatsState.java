package dev.submergedparkour.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Top-level multi-map state, saved as schema 3. */
public final class StatsState {
    public static final int CURRENT_SCHEMA = 3;
    public static final String BUILTIN_MAP_ID = "submerged";

    public int schemaVersion = CURRENT_SCHEMA;
    public String selectedMapId = BUILTIN_MAP_ID;
    public boolean chartVisible = false;
    public List<MapState> maps = new ArrayList<MapState>();

    /** For Gson. */
    public StatsState() {
    }

    public static StatsState fresh(CourseData builtin) {
        StatsState state = new StatsState();
        state.maps.add(MapState.fresh(builtin, true, BUILTIN_MAP_ID));
        state.selectedMapId = BUILTIN_MAP_ID;
        state.normalize(builtin);
        return state;
    }

    /**
     * Repairs the map list, ensures the bundled Submerged map always exists,
     * de-duplicates ids, and selects a valid map.
     */
    public void normalize(CourseData builtin) {
        schemaVersion = CURRENT_SCHEMA;
        List<MapState> source = maps == null ? new ArrayList<MapState>() : maps;
        List<MapState> valid = new ArrayList<MapState>();
        Set<String> ids = new HashSet<String>();
        for (MapState map : source) {
            if (map == null) {
                continue;
            }
            if (map.id == null || map.id.trim().isEmpty()) {
                map.id = "map_" + (valid.size() + 1);
            }
            if (ids.contains(map.id) || !map.hasUsableCourse()) {
                continue;
            }
            map.normalize();
            ids.add(map.id);
            valid.add(map);
        }

        MapState bundled = null;
        for (MapState map : valid) {
            if (BUILTIN_MAP_ID.equals(map.id)) {
                bundled = map;
                break;
            }
        }
        if (bundled == null) {
            bundled = MapState.fresh(builtin, true, BUILTIN_MAP_ID);
            valid.add(0, bundled);
        } else {
            bundled.builtin = true;
        }
        maps = valid;

        boolean selectedExists = false;
        for (MapState map : maps) {
            if (map.id.equals(selectedMapId)) {
                selectedExists = true;
                break;
            }
        }
        if (!selectedExists) {
            selectedMapId = bundled.id;
        }
    }

    public MapState selectedMap() {
        for (MapState map : maps) {
            if (map.id.equals(selectedMapId)) {
                return map;
            }
        }
        if (maps.isEmpty()) {
            throw new IllegalStateException("StatsState has no maps; call normalize first");
        }
        selectedMapId = maps.get(0).id;
        return maps.get(0);
    }

    public MapState mapById(String id) {
        for (MapState map : maps) {
            if (map.id.equals(id)) {
                return map;
            }
        }
        return null;
    }
}
