package dev.submergedparkour.model;

import dev.submergedparkour.importer.MapImportException;
import dev.submergedparkour.importer.MapImporter;
import dev.submergedparkour.storage.StatsStore;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Owns the mutable multi-map state and applies the manual-input rules.
 * Every mutator writes through to disk on the client thread.
 */
public final class StatsTracker {
    private static final Logger LOGGER = LogManager.getLogger("submergedparkour");
    public static final int MAX_JUMP_NAME_LENGTH = 64;

    private final CourseData builtin;
    private final Path file;
    private final StatsState state;
    private boolean lastSaveFailed;

    private StatsTracker(CourseData builtin, Path file, StatsState state) {
        this.builtin = builtin;
        this.file = file;
        this.state = state;
    }

    public static StatsTracker open(CourseData builtin, Path file) {
        StatsState loaded = StatsStore.load(file, builtin);
        return new StatsTracker(builtin, file, loaded);
    }

    public StatsState state() {
        return state;
    }

    /** Current map profile (the one selected in the dropdown). */
    public MapState map() {
        return state.selectedMap();
    }

    public List<MapState> maps() {
        return Collections.unmodifiableList(state.maps);
    }

    public boolean lastSaveFailed() {
        return lastSaveFailed;
    }

    public CheckpointForecast forecast() {
        MapState selected = map();
        return StatsCalculator.forecast(selected, selected.currentCheckpoint);
    }

    public CheckpointForecast forecast(int checkpointNumber) {
        return StatsCalculator.forecast(map(), checkpointNumber);
    }

    /** Switches the selected map; each map keeps its own CP and undo state. */
    public void selectMap(String id) {
        if (state.mapById(id) == null) {
            throw new IllegalArgumentException("Unknown map id: " + id);
        }
        state.selectedMapId = id;
        save();
    }

    public void setCurrentCheckpoint(int checkpointNumber) {
        MapState selected = map();
        if (checkpointNumber < 1 || checkpointNumber > selected.checkpointCount()) {
            throw new IllegalArgumentException("Checkpoint out of range: " + checkpointNumber);
        }
        selected.currentCheckpoint = checkpointNumber;
        save();
    }

    /** Cycles with wrap-around, so both arrow buttons work on every map. */
    public void stepCheckpoint(int delta) {
        MapState selected = map();
        int count = selected.checkpointCount();
        int zeroBased = Math.floorMod(selected.currentCheckpoint - 1 + delta, count);
        setCurrentCheckpoint(zeroBased + 1);
    }

    /**
     * Sets the effective Strat (column G) or Turn (column H) tier of one jump
     * in the current checkpoint.  Difficulty changes do not consume the
     * death/clear undo slot.
     */
    public void setDifficulty(int jumpIndex, boolean strafeColumn, DifficultyTier tier) {
        if (tier == null) {
            throw new IllegalArgumentException("Difficulty tier must not be null");
        }
        JumpStats jump = currentJump(jumpIndex);
        if (strafeColumn) {
            jump.strafeTier = tier;
        } else {
            jump.turnTier = tier;
        }
        save();
    }

    /** Advances one difficulty cell No -> Easy -> Medium -> Hard -> No and saves it. */
    public DifficultyTier cycleDifficulty(int jumpIndex, boolean strafeColumn) {
        JumpStats jump = currentJump(jumpIndex);
        DifficultyTier current = strafeColumn ? jump.strafeTier : jump.turnTier;
        if (current == null) {
            throw new IllegalStateException("Difficulty tiers are not normalized");
        }
        DifficultyTier next = current.next();
        if (strafeColumn) {
            jump.strafeTier = next;
        } else {
            jump.turnTier = next;
        }
        save();
        return next;
    }

    private JumpStats currentJump(int jumpIndex) {
        CheckpointStats cp = map().stats(map().currentCheckpoint);
        if (jumpIndex < 0 || jumpIndex >= cp.jumps.size()) {
            throw new IllegalArgumentException("Jump index out of range: " + jumpIndex);
        }
        return cp.jumps.get(jumpIndex);
    }

    /** jumpIndex is zero-based within the current checkpoint. */
    public void recordDeath(int jumpIndex) {
        MapState selected = map();
        int checkpoint = selected.currentCheckpoint;
        CheckpointStats cp = selected.stats(checkpoint);
        if (jumpIndex < 0 || jumpIndex >= cp.jumps.size()) {
            throw new IllegalArgumentException("Jump index out of range: " + jumpIndex);
        }
        for (int i = 0; i <= jumpIndex; i++) {
            JumpStats jump = cp.jumps.get(i);
            jump.attempts++;
            if (i < jumpIndex) {
                jump.successes++;
            }
        }
        selected.lastAction = new LastAction(LastAction.Type.DEATH, checkpoint, jumpIndex);
        save();
    }

    public void recordCheckpointClear() {
        MapState selected = map();
        int checkpoint = selected.currentCheckpoint;
        for (JumpStats jump : selected.stats(checkpoint).jumps) {
            jump.attempts++;
            jump.successes++;
        }
        selected.lastAction = new LastAction(LastAction.Type.CLEAR, checkpoint, -1);
        save();
    }

    /** Reverts exactly the most recent death/clear action of the selected map. */
    public boolean undoLast() {
        MapState selected = map();
        LastAction action = selected.lastAction;
        if (action == null) {
            return false;
        }
        CheckpointStats cp = selected.stats(action.checkpoint);
        if (!canUndo(cp, action)) {
            selected.lastAction = null;
            save();
            return false;
        }
        if (action.type == LastAction.Type.DEATH) {
            for (int i = 0; i <= action.jumpIndex; i++) {
                JumpStats jump = cp.jumps.get(i);
                jump.attempts--;
                if (i < action.jumpIndex) {
                    jump.successes--;
                }
            }
        } else {
            for (JumpStats jump : cp.jumps) {
                jump.attempts--;
                jump.successes--;
            }
        }
        selected.lastAction = null;
        save();
        return true;
    }

    private static boolean canUndo(CheckpointStats cp, LastAction action) {
        if (action.type == LastAction.Type.DEATH) {
            if (action.jumpIndex < 0 || action.jumpIndex >= cp.jumps.size()) {
                return false;
            }
            for (int i = 0; i <= action.jumpIndex; i++) {
                JumpStats jump = cp.jumps.get(i);
                if (jump.attempts < 1 || (i < action.jumpIndex && jump.successes < 1)) {
                    return false;
                }
            }
            return true;
        }
        if (action.type == LastAction.Type.CLEAR) {
            for (JumpStats jump : cp.jumps) {
                if (jump.attempts < 1 || jump.successes < 1) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    /**
     * Clears counters of the current checkpoint on the selected map.  Player
     * difficulty choices are settings, so they survive this reset.
     */
    public void resetCurrentCheckpoint() {
        MapState selected = map();
        int checkpoint = selected.currentCheckpoint;
        CheckpointStats previous = selected.stats(checkpoint);
        CheckpointStats cleared = new CheckpointStats(checkpoint, previous.jumps.size());
        for (int i = 0; i < cleared.jumps.size(); i++) {
            cleared.jumps.get(i).strafeTier = previous.jumps.get(i).strafeTier;
            cleared.jumps.get(i).turnTier = previous.jumps.get(i).turnTier;
        }
        selected.checkpoints.set(checkpoint - 1, cleared);
        if (selected.lastAction != null && selected.lastAction.checkpoint == checkpoint) {
            selected.lastAction = null;
        }
        save();
    }

    /**
     * Reads and validates a workbook without modifying saved state.  The UI
     * uses this first so a name collision can be presented as an explicit
     * Overwrite / Cancel choice.
     */
    public MapImportPreview prepareImport(File xlsxFile) throws MapImportException {
        CourseData imported;
        try {
            imported = MapImporter.importFile(xlsxFile);
        } catch (IOException e) {
            throw new MapImportException("Could not read the workbook: " + e.getMessage());
        } catch (RuntimeException e) {
            throw new MapImportException("Could not import this workbook: " + e.getMessage());
        }
        return new MapImportPreview(imported, findMapByName(imported.map()) != null);
    }

    /**
     * Applies a preview returned by {@link #prepareImport(File)}.  An existing
     * name is updated only when overwriteExisting is true; otherwise it is
     * rejected so callers cannot bypass the confirmation prompt.
     */
    public MapImportResult applyImport(MapImportPreview preview, boolean overwriteExisting) {
        if (preview == null) {
            throw new IllegalArgumentException("Import preview is required");
        }
        CourseData imported = preview.course();
        MapState existing = findMapByName(imported.map());
        if (existing != null && !overwriteExisting) {
            throw new IllegalStateException(
                    "Map '" + imported.map() + "' already exists; overwrite confirmation is required"
            );
        }
        boolean updated = existing != null;
        MapState target;
        if (existing == null) {
            target = MapState.fresh(imported, false, uniqueMapId(imported.map()));
            state.maps.add(target);
        } else {
            MapState replacement = new MapState();
            replacement.id = existing.id;
            replacement.name = imported.map();
            replacement.sourceSheet = imported.sourceSheet();
            replacement.sourceFileName = imported.sourceWorkbook();
            replacement.builtin = existing.builtin;
            replacement.jumpCount = imported.jumpCount();
            replacement.currentCheckpoint = existing.currentCheckpoint;
            replacement.lastAction = existing.lastAction;
            replacement.course = new ArrayList<CheckpointDefinition>(imported.checkpoints());
            replacement.checkpoints = existing.checkpoints;
            replacement.normalize();
            state.maps.set(state.maps.indexOf(existing), replacement);
            target = replacement;
        }
        state.selectedMapId = target.id;
        save();
        return new MapImportResult(
                target.name, target.checkpointCount(), target.jumpCount(), updated
        );
    }

    /** Deletes the selected map only when it was imported, never the built-in one. */
    public void deleteSelectedMap() {
        MapState selected = map();
        if (selected.builtin) {
            throw new IllegalStateException("The built-in Submerged map cannot be deleted");
        }
        state.maps.remove(selected);
        state.selectedMapId = StatsState.BUILTIN_MAP_ID;
        save();
    }

    /**
     * Deletes one jump from the current checkpoint of an imported map.  Later
     * jumps shift up by one and keep their own counters and effective tiers.
     * The map's undo slot is cleared because its indices no longer describe
     * the edited course.
     */
    public void deleteJump(int jumpIndex) {
        MapState selected = editableMap();
        int checkpointNumber = selected.currentCheckpoint;
        CheckpointDefinition cp = selected.checkpoint(checkpointNumber);
        int jumpCount = cp.jumpCount();
        if (jumpIndex < 0 || jumpIndex >= jumpCount) {
            throw new IllegalArgumentException("Jump index out of range: " + jumpIndex);
        }
        if (jumpCount <= 1) {
            throw new IllegalStateException("A checkpoint must keep at least one jump");
        }
        CheckpointStats oldStats = selected.stats(checkpointNumber);
        List<JumpDefinition> newDefinitions = new ArrayList<JumpDefinition>(jumpCount - 1);
        List<JumpStats> newStats = new ArrayList<JumpStats>(jumpCount - 1);
        for (int i = 0; i < jumpCount; i++) {
            if (i == jumpIndex) {
                continue;
            }
            JumpDefinition oldDefinition = cp.jumps().get(i);
            newDefinitions.add(new JumpDefinition(
                    newDefinitions.size() + 1,
                    oldDefinition.name(),
                    oldDefinition.strafeTier(),
                    oldDefinition.turnTier(),
                    oldDefinition.strafeRaw(),
                    oldDefinition.turnRaw(),
                    oldDefinition.sourceRow()
            ));
            newStats.add(copyStats(oldStats.jumps.get(i)));
        }
        replaceCheckpoint(selected, checkpointNumber, newDefinitions, newStats);
        save();
    }

    /**
     * Inserts a named jump immediately after jumpIndex (before the next jump,
     * or at the end when jumpIndex is the last jump).  Both the new jump's
     * reference tiers and its initial effective tiers are Easy.
     */
    public void insertJumpAfter(int jumpIndex, String rawName) {
        MapState selected = editableMap();
        String name = rawName == null ? "" : rawName.trim().replaceAll("\\s+", " ");
        if (name.isEmpty()) {
            throw new IllegalArgumentException("Jump name must not be empty");
        }
        if (name.length() > MAX_JUMP_NAME_LENGTH) {
            throw new IllegalArgumentException("Jump name must be at most 64 characters");
        }
        int checkpointNumber = selected.currentCheckpoint;
        CheckpointDefinition cp = selected.checkpoint(checkpointNumber);
        int jumpCount = cp.jumpCount();
        if (jumpIndex < 0 || jumpIndex >= jumpCount) {
            throw new IllegalArgumentException("Jump index out of range: " + jumpIndex);
        }
        CheckpointStats oldStats = selected.stats(checkpointNumber);
        List<JumpDefinition> newDefinitions = new ArrayList<JumpDefinition>(jumpCount + 1);
        List<JumpStats> newStats = new ArrayList<JumpStats>(jumpCount + 1);
        for (int i = 0; i < jumpCount; i++) {
            JumpDefinition oldDefinition = cp.jumps().get(i);
            newDefinitions.add(new JumpDefinition(
                    newDefinitions.size() + 1,
                    oldDefinition.name(),
                    oldDefinition.strafeTier(),
                    oldDefinition.turnTier(),
                    oldDefinition.strafeRaw(),
                    oldDefinition.turnRaw(),
                    oldDefinition.sourceRow()
            ));
            newStats.add(copyStats(oldStats.jumps.get(i)));
            if (i == jumpIndex) {
                int insertedIndex = newDefinitions.size() + 1;
                newDefinitions.add(new JumpDefinition(
                        insertedIndex,
                        name,
                        DifficultyTier.EASY,
                        DifficultyTier.EASY,
                        "",
                        "",
                        0
                ));
                JumpStats inserted = new JumpStats();
                inserted.strafeTier = DifficultyTier.EASY;
                inserted.turnTier = DifficultyTier.EASY;
                newStats.add(inserted);
            }
        }
        replaceCheckpoint(selected, checkpointNumber, newDefinitions, newStats);
        save();
    }

    private MapState editableMap() {
        MapState selected = map();
        if (selected.builtin) {
            throw new IllegalStateException("The built-in Submerged map cannot be edited");
        }
        return selected;
    }

    private static JumpStats copyStats(JumpStats source) {
        JumpStats copy = new JumpStats(source.attempts, source.successes);
        copy.strafeTier = source.strafeTier;
        copy.turnTier = source.turnTier;
        return copy;
    }

    private static void replaceCheckpoint(
            MapState selected,
            int checkpointNumber,
            List<JumpDefinition> definitions,
            List<JumpStats> stats
    ) {
        selected.course.set(checkpointNumber - 1,
                new CheckpointDefinition(checkpointNumber, definitions));
        CheckpointStats replacement = new CheckpointStats(checkpointNumber, definitions.size());
        replacement.jumps = new ArrayList<JumpStats>(stats);
        selected.checkpoints.set(checkpointNumber - 1, replacement);
        // A stored undo action refers to pre-edit indices; never apply it to
        // a structurally edited course.
        selected.lastAction = null;
        selected.normalize();
    }

    private MapState findMapByName(String name) {
        for (MapState candidate : state.maps) {
            if (candidate.name != null && candidate.name.equalsIgnoreCase(name)) {
                return candidate;
            }
        }
        return null;
    }

    private String uniqueMapId(String name) {
        String slug = name.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (slug.isEmpty()) {
            slug = "map";
        }
        if (slug.length() > 32) {
            slug = slug.substring(0, 32);
        }
        String candidate = slug;
        int suffix = 2;
        while (state.mapById(candidate) != null
                || StatsState.BUILTIN_MAP_ID.equals(candidate)) {
            candidate = slug + "_" + suffix++;
        }
        return candidate;
    }

    public void toggleChart() {
        state.chartVisible = !state.chartVisible;
        save();
    }

    public void setChartVisible(boolean visible) {
        if (state.chartVisible != visible) {
            state.chartVisible = visible;
            save();
        }
    }

    private void save() {
        try {
            StatsStore.save(file, state);
            lastSaveFailed = false;
        } catch (IOException e) {
            lastSaveFailed = true;
            LOGGER.error("Could not save statistics to {}", file, e);
        }
    }
}
