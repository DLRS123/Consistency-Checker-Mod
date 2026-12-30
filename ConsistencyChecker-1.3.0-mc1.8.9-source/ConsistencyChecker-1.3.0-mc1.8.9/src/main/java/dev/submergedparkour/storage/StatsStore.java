package dev.submergedparkour.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.submergedparkour.model.CourseData;
import dev.submergedparkour.model.LastAction;
import dev.submergedparkour.model.MapState;
import dev.submergedparkour.model.CheckpointStats;
import dev.submergedparkour.model.StatsState;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/** JSON persistence with atomic replace and a best-effort backup of corrupt files. */
public final class StatsStore {
    private static final Logger LOGGER = LogManager.getLogger("submergedparkour");
    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create();

    private StatsStore() {
    }

    public static StatsState load(Path file, CourseData course) {
        if (!Files.exists(file)) {
            return StatsState.fresh(course);
        }
        try {
            String json = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            StatsState state = parseJson(json, course);
            state.normalize(course);
            return state;
        } catch (IOException | RuntimeException e) {
            LOGGER.error("Could not read {}; starting with clean statistics", file, e);
            backupCorruptFile(file);
            return StatsState.fresh(course);
        }
    }

    private static StatsState parseJson(String json, CourseData builtin) {
        JsonElement root = new JsonParser().parse(json);
        if (root == null || !root.isJsonObject()) {
            throw new IllegalArgumentException("Stats JSON is not an object");
        }
        JsonObject object = root.getAsJsonObject();
        int schemaVersion = 0;
        if (object.has("schemaVersion") && !object.get("schemaVersion").isJsonNull()) {
            schemaVersion = object.get("schemaVersion").getAsInt();
        }
        if (schemaVersion < StatsState.CURRENT_SCHEMA) {
            LegacyStatsState legacy = GSON.fromJson(object, LegacyStatsState.class);
            if (legacy == null) {
                throw new IllegalArgumentException("Legacy stats JSON is empty");
            }
            StatsState migrated = legacy.toState(builtin);
            LOGGER.info("Migrating statistics file from schema {} to {}", schemaVersion, StatsState.CURRENT_SCHEMA);
            return migrated;
        }
        StatsState state = GSON.fromJson(object, StatsState.class);
        if (state == null) {
            throw new IllegalArgumentException("Stats JSON is empty");
        }
        return state;
    }

    public static void save(Path file, StatsState state) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(
                temporary,
                GSON.toJson(state).getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE
        );
        try {
            Files.move(
                    temporary,
                    file,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
            );
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void backupCorruptFile(Path file) {
        try {
            Path backup = file.resolveSibling(
                    file.getFileName() + ".broken-" + System.currentTimeMillis()
            );
            Files.move(file, backup, StandardCopyOption.REPLACE_EXISTING);
            LOGGER.warn("Moved unreadable statistics file to {}", backup);
        } catch (IOException e) {
            LOGGER.warn("Could not back up unreadable statistics file {}", file, e);
        }
    }

    /** Shape of the v1.0/v1.1 single-map file, used only for migration. */
    private static final class LegacyStatsState {
        int schemaVersion;
        int currentCheckpoint = 1;
        boolean chartVisible;
        List<CheckpointStats> checkpoints = new ArrayList<CheckpointStats>();
        LastAction lastAction;

        StatsState toState(CourseData builtin) {
            MapState base = MapState.fresh(builtin, true, StatsState.BUILTIN_MAP_ID);
            base.currentCheckpoint = currentCheckpoint;
            base.lastAction = lastAction;
            if (checkpoints != null) {
                base.checkpoints = checkpoints;
            }
            StatsState state = new StatsState();
            state.chartVisible = chartVisible;
            state.selectedMapId = StatsState.BUILTIN_MAP_ID;
            state.maps.add(base);
            return state;
        }
    }
}
