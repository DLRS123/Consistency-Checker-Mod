package dev.submergedparkour.model;

import dev.submergedparkour.storage.StatsStore;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class StatsTrackerTest {
    private static final CourseData COURSE = CourseData.builtin();

    @Rule
    public final TemporaryFolder temporary = new TemporaryFolder();
    private Path tempDir;

    @Before
    public void setUp() throws IOException {
        tempDir = temporary.newFolder("stats").toPath();
    }

    @Test
    public void deathAtThirdJumpCreditsPriorJumpsAndPunishesOnlyTheFailedJump() {
        StatsTracker tracker = StatsTracker.open(COURSE, tempDir.resolve("stats.json"));
        tracker.recordDeath(2); // zero-based: third jump

        assertCounts(tracker, 1, 0, 1, 1);
        assertCounts(tracker, 1, 1, 1, 1);
        assertCounts(tracker, 1, 2, 1, 0);
        assertCounts(tracker, 1, 3, 0, 0);
        assertEquals(LastAction.Type.DEATH, tracker.map().lastAction.type);
        assertEquals(2, tracker.map().lastAction.jumpIndex);
    }

    @Test
    public void repeatedFailuresAndClearBuildArrivalLevelCounts() {
        StatsTracker tracker = StatsTracker.open(COURSE, tempDir.resolve("stats.json"));
        tracker.recordDeath(2);
        tracker.recordDeath(2);
        tracker.recordDeath(0);
        tracker.recordCheckpointClear();

        assertCounts(tracker, 1, 0, 4, 3);
        assertCounts(tracker, 1, 1, 3, 3);
        assertCounts(tracker, 1, 2, 3, 1);
        for (int i = 3; i < 9; i++) {
            assertCounts(tracker, 1, i, 1, 1);
        }
        JumpForecast forecast = tracker.forecast().jumps().get(2);
        assertEquals(3, forecast.attempts());
        assertEquals(1, forecast.successes());
        assertEquals(1.0 / 3.0, forecast.observedRate(), 1.0e-12);
    }

    @Test
    public void undoRestoresBothDirectAndImpliedCountsForDeathAndClear() {
        StatsTracker tracker = StatsTracker.open(COURSE, tempDir.resolve("stats.json"));
        tracker.recordDeath(2);
        assertTrue(tracker.undoLast());
        for (int i = 0; i < 9; i++) {
            assertCounts(tracker, 1, i, 0, 0);
        }
        assertFalse(tracker.undoLast());
        assertCounts(tracker, 1, 2, 0, 0);

        tracker.recordCheckpointClear();
        assertCounts(tracker, 1, 0, 1, 1);
        assertCounts(tracker, 1, 8, 1, 1);
        assertTrue(tracker.undoLast());
        for (int i = 0; i < 9; i++) {
            assertCounts(tracker, 1, i, 0, 0);
        }

        // A death at jump 1 has no implied successes and is undoable as well.
        tracker.recordDeath(0);
        assertCounts(tracker, 1, 0, 1, 0);
        assertTrue(tracker.undoLast());
        assertCounts(tracker, 1, 0, 0, 0);
    }

    @Test
    public void resetOnlyClearsCurrentCheckpointAndDoesNotLeaveDanglingUndo() {
        Path file = tempDir.resolve("stats.json");
        StatsTracker tracker = StatsTracker.open(COURSE, file);
        tracker.setCurrentCheckpoint(2);
        tracker.recordCheckpointClear();
        tracker.setCurrentCheckpoint(1);
        tracker.recordDeath(1);

        tracker.resetCurrentCheckpoint();
        for (int i = 0; i < 9; i++) {
            assertCounts(tracker, 1, i, 0, 0);
        }
        assertTrue(tracker.map().stats(2).jumps.stream().allMatch(j -> j.attempts == 1 && j.successes == 1));
        assertNull(tracker.map().lastAction);
        assertFalse(tracker.undoLast());
        assertCounts(tracker, 2, 0, 1, 1);
    }

    @Test
    public void selectionChartAndCountersSurviveReload() {
        Path file = tempDir.resolve("nested").resolve("stats.json");
        StatsTracker tracker = StatsTracker.open(COURSE, file);
        tracker.stepCheckpoint(-1);
        assertEquals(16, tracker.map().currentCheckpoint);
        tracker.stepCheckpoint(1);
        assertEquals(1, tracker.map().currentCheckpoint);
        tracker.stepCheckpoint(1);
        tracker.recordDeath(4);
        tracker.toggleChart();
        assertTrue(Files.exists(file));
        assertFalse(tracker.lastSaveFailed());

        StatsTracker reloaded = StatsTracker.open(COURSE, file);
        assertEquals(2, reloaded.map().currentCheckpoint);
        assertTrue(reloaded.state().chartVisible);
        assertCounts(reloaded, 2, 3, 1, 1);
        assertCounts(reloaded, 2, 4, 1, 0);
        assertEquals(LastAction.Type.DEATH, reloaded.map().lastAction.type);
        assertTrue(reloaded.undoLast());
        assertCounts(reloaded, 2, 4, 0, 0);
    }

    @Test
    public void sameClassHistoryInAnotherCheckpointChangesForecast() {
        StatsTracker tracker = StatsTracker.open(COURSE, tempDir.resolve("stats.json"));
        JumpDefinition target = COURSE.checkpoint(1).jumps().get(0); // reference MEDIUM x MEDIUM
        double before = tracker.forecast(1).jumps().get(0).nextSuccess();

        // CP 6: jump 6 is a reference MEDIUM x MEDIUM slime (source row 99).
        JumpDefinition peer = COURSE.checkpoint(6).jumps().get(5); // slime, wdwa / yes
        assertEquals(DifficultyClass.MEDIUM_MEDIUM, peer.difficultyClass());
        tracker.setCurrentCheckpoint(6);
        for (int i = 0; i < 20; i++) {
            tracker.recordDeath(5); // die at jump 6
        }
        double after = tracker.forecast(1).jumps().get(0).nextSuccess();
        assertTrue("20 consecutive failures at a peer should lower the target forecast", after < before);
        assertEquals(9, tracker.forecast(1).jumps().size());
        assertEquals(target.difficultyClass(), tracker.forecast(1).jumps().get(0).definition().difficultyClass());
    }

    @Test
    public void difficultyCycleLowersForecastInOrderAndRestoresAtNo() {
        Path file = tempDir.resolve("stats.json");
        StatsTracker tracker = StatsTracker.open(COURSE, file);
        int row = 4; // CP1 jump 5, reference No x No
        JumpStats stats = tracker.map().jump(1, row);
        assertEquals(DifficultyTier.NO, stats.strafeTier);
        assertEquals(DifficultyTier.NO, stats.turnTier);
        double baseline = tracker.forecast().jumps().get(row).nextSuccess();
        double baselineClear = tracker.forecast().nextClearProbability();

        assertEquals(DifficultyTier.EASY, tracker.cycleDifficulty(row, true));
        double afterEasy = tracker.forecast().jumps().get(row).nextSuccess();
        assertTrue(afterEasy < baseline);
        assertEquals(DifficultyTier.MEDIUM, tracker.cycleDifficulty(row, true));
        double afterMedium = tracker.forecast().jumps().get(row).nextSuccess();
        assertTrue(afterMedium < afterEasy);
        assertEquals(DifficultyTier.HARD, tracker.cycleDifficulty(row, true));
        JumpForecast hard = tracker.forecast().jumps().get(row);
        assertEquals(DifficultyClass.HARD_NO, hard.difficultyClass());
        assertTrue(hard.nextSuccess() < afterMedium);
        assertTrue(tracker.forecast().nextClearProbability() < baselineClear);
        assertEquals(DifficultyTier.HARD, stats.strafeTier);
        assertEquals(DifficultyTier.NO, stats.turnTier);
        assertEquals(DifficultyTier.NO, tracker.cycleDifficulty(row, true));
        assertEquals(baseline, tracker.forecast().jumps().get(row).nextSuccess(), 1.0e-12);
        assertEquals(baselineClear, tracker.forecast().nextClearProbability(), 1.0e-12);
    }

    @Test
    public void difficultyAdjustmentsSurviveReloadAndTrackColumnIndependently() {
        Path file = tempDir.resolve("stats.json");
        StatsTracker tracker = StatsTracker.open(COURSE, file);
        tracker.recordDeath(2);
        // Difficulty edits are settings, not outcomes: Undo still belongs to the death.
        tracker.setDifficulty(2, true, DifficultyTier.HARD);
        tracker.setDifficulty(2, false, DifficultyTier.EASY);
        assertEquals(LastAction.Type.DEATH, tracker.map().lastAction.type);
        assertEquals(DifficultyTier.HARD, tracker.map().jump(1, 2).strafeTier);
        assertEquals(DifficultyTier.EASY, tracker.map().jump(1, 2).turnTier);
        assertEquals(DifficultyTier.MEDIUM, tracker.map().jump(1, 0).strafeTier);
        assertEquals(DifficultyTier.MEDIUM, tracker.map().jump(1, 0).turnTier);

        StatsTracker reloaded = StatsTracker.open(COURSE, file);
        JumpStats loaded = reloaded.map().jump(1, 2);
        assertCounts(reloaded, 1, 2, 1, 0);
        assertEquals(DifficultyTier.HARD, loaded.strafeTier);
        assertEquals(DifficultyTier.EASY, loaded.turnTier);
        assertEquals(DifficultyClass.HARD_EASY, reloaded.forecast().jumps().get(2).difficultyClass());
        assertTrue(reloaded.undoLast());
        assertCounts(reloaded, 1, 2, 0, 0);
        assertEquals(DifficultyTier.HARD, reloaded.map().jump(1, 2).strafeTier);
        assertEquals(DifficultyTier.EASY, reloaded.map().jump(1, 2).turnTier);
    }

    @Test
    public void resetClearsCountersButKeepsPlayerDifficultyChoices() {
        Path file = tempDir.resolve("stats.json");
        StatsTracker tracker = StatsTracker.open(COURSE, file);
        tracker.setDifficulty(2, true, DifficultyTier.HARD);
        tracker.setDifficulty(2, false, DifficultyTier.EASY);
        tracker.recordDeath(2);
        tracker.resetCurrentCheckpoint();

        JumpStats stats = tracker.map().jump(1, 2);
        assertEquals(0, stats.attempts);
        assertEquals(0, stats.successes);
        assertNull(tracker.map().lastAction);
        assertEquals(DifficultyTier.HARD, stats.strafeTier);
        assertEquals(DifficultyTier.EASY, stats.turnTier);
        assertEquals(DifficultyClass.HARD_EASY, tracker.forecast().jumps().get(2).difficultyClass());

        StatsTracker reloaded = StatsTracker.open(COURSE, file);
        assertEquals(DifficultyTier.HARD, reloaded.map().jump(1, 2).strafeTier);
        assertEquals(DifficultyTier.EASY, reloaded.map().jump(1, 2).turnTier);
    }

    @Test
    public void legacyVersionOneStateLoadsWithReferenceTiersAndCounts() throws IOException {
        Path file = tempDir.resolve("stats.json");
        String versionOne = "{"
                + "\"schemaVersion\":1,"
                + "\"currentCheckpoint\":1,"
                + "\"chartVisible\":true,"
                + "\"checkpoints\":[{\"checkpoint\":1,\"jumps\":[{\"attempts\":2,\"successes\":1}]}],"
                + "\"lastAction\":null"
                + "}";
        Files.write(file, versionOne.getBytes(StandardCharsets.UTF_8));

        StatsTracker tracker = StatsTracker.open(COURSE, file);
        assertEquals(StatsState.CURRENT_SCHEMA, tracker.state().schemaVersion);
        assertEquals(3, tracker.state().schemaVersion);
        assertTrue(tracker.state().chartVisible);
        assertEquals(StatsState.BUILTIN_MAP_ID, tracker.state().selectedMapId);
        assertEquals(1, tracker.maps().size());
        assertCounts(tracker, 1, 0, 2, 1);
        JumpDefinition first = COURSE.checkpoint(1).jumps().get(0);
        assertEquals(first.strafeTier(), tracker.map().jump(1, 0).strafeTier);
        assertEquals(first.turnTier(), tracker.map().jump(1, 0).turnTier);
        assertEquals(CourseData.builtin().checkpoint(8).jumps().get(3).strafeTier(),
                tracker.map().jump(8, 3).strafeTier);
        assertEquals(DifficultyClass.MEDIUM_MEDIUM, tracker.forecast().jumps().get(0).difficultyClass());

        // Changing a cell upgrades and rewrites the file to the multi-map schema 3.
        assertEquals(DifficultyTier.HARD, tracker.cycleDifficulty(0, true));
        StatsTracker reloaded = StatsTracker.open(COURSE, file);
        assertCounts(reloaded, 1, 0, 2, 1);
        assertEquals(DifficultyTier.HARD, reloaded.map().jump(1, 0).strafeTier);
        assertEquals(DifficultyTier.MEDIUM, reloaded.map().jump(1, 0).turnTier);
        String saved = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        assertTrue(saved.contains("\"schemaVersion\": 3"));
        assertTrue(saved.contains("\"strafeTier\": \"HARD\""));
        assertTrue(saved.contains("\"turnTier\": \"MEDIUM\""));
        assertTrue(saved.contains("\"id\": \"submerged\""));
        assertTrue(saved.contains("\"maps\": ["));
    }

    @Test
    public void legacyVersionTwoStateMigratesToBuiltinMapWithCustomTiersIntact() throws IOException {
        Path file = tempDir.resolve("stats.json");
        String versionTwo = "{"
                + "\"schemaVersion\":2,"
                + "\"currentCheckpoint\":1,"
                + "\"chartVisible\":true,"
                + "\"checkpoints\":[{\"checkpoint\":1,\"jumps\":["
                + "{\"attempts\":3,\"successes\":2,\"strafeTier\":\"HARD\",\"turnTier\":\"EASY\"},"
                + "{\"attempts\":1,\"successes\":0,\"strafeTier\":\"MEDIUM\",\"turnTier\":\"HARD\"}"
                + "]}],"
                + "\"lastAction\":{\"type\":\"DEATH\",\"checkpoint\":1,\"jumpIndex\":1}"
                + "}";
        Files.write(file, versionTwo.getBytes(StandardCharsets.UTF_8));

        StatsTracker tracker = StatsTracker.open(COURSE, file);
        assertEquals(3, tracker.state().schemaVersion);
        assertEquals(1, tracker.maps().size());
        assertEquals(StatsState.BUILTIN_MAP_ID, tracker.state().selectedMapId);
        MapState builtin = tracker.map();
        assertEquals("Submerged", builtin.name);
        assertTrue(builtin.builtin);
        assertTrue(tracker.state().chartVisible);
        assertEquals(1, builtin.currentCheckpoint);
        assertCounts(tracker, 1, 0, 3, 2);
        assertEquals(DifficultyTier.HARD, builtin.jump(1, 0).strafeTier);
        assertEquals(DifficultyTier.EASY, builtin.jump(1, 0).turnTier);
        assertEquals(DifficultyTier.MEDIUM, builtin.jump(1, 1).strafeTier);
        assertEquals(DifficultyTier.HARD, builtin.jump(1, 1).turnTier);
        assertEquals(DifficultyClass.HARD_EASY, tracker.forecast().jumps().get(0).difficultyClass());
        assertEquals(LastAction.Type.DEATH, builtin.lastAction.type);
        assertTrue(tracker.undoLast());
        assertCounts(tracker, 1, 0, 2, 1);
        assertCounts(tracker, 1, 1, 0, 0);
        assertEquals(DifficultyTier.HARD, builtin.jump(1, 0).strafeTier);
        assertEquals(DifficultyTier.EASY, builtin.jump(1, 0).turnTier);
        String saved = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        assertTrue(saved.contains("\"schemaVersion\": 3"));
        assertTrue(saved.contains("\"strafeTier\": \"HARD\""));
    }

    @Test
    public void importSampleWorkbookAddsMicrocosmsAsASeparateSelectableMap() throws Exception {
        Path file = tempDir.resolve("stats.json");
        StatsTracker tracker = StatsTracker.open(COURSE, file);
        tracker.recordDeath(2);

        MapImportPreview preview = tracker.prepareImport(fixture("test_sheet.xlsx"));
        assertFalse(preview.existing());
        assertEquals(1, tracker.maps().size());
        MapImportResult result = tracker.applyImport(preview, false);
        assertFalse(result.updatedExisting());
        assertEquals("Microcosms", result.mapName());
        assertEquals(8, result.checkpointCount());
        assertEquals(54, result.jumpCount());
        assertEquals(2, tracker.maps().size());

        MapState builtin = tracker.maps().get(0);
        MapState imported = tracker.map();
        assertEquals("Submerged", builtin.name);
        assertTrue(builtin.builtin);
        assertEquals("Microcosms", imported.name);
        assertEquals("HPK Microcosms", imported.sourceSheet);
        assertEquals("test_sheet.xlsx", imported.sourceFileName);
        assertFalse(imported.builtin);
        assertEquals(imported.id, tracker.state().selectedMapId);
        assertEquals(8, imported.checkpointCount());
        assertEquals(54, imported.jumpCount());
        assertArrayEquals(new int[]{5, 6, 8, 7, 7, 8, 10, 3},
                imported.course().stream().mapToInt(CheckpointDefinition::jumpCount).toArray());
        assertEquals("first jump", imported.checkpoint(1).jumps().get(0).name());
        assertEquals("third jump", imported.checkpoint(8).jumps().get(2).name());
        assertEquals(106, imported.checkpoint(8).jumps().get(0).sourceRow());
        assertEquals(5, tracker.forecast().jumps().size());
        assertEquals(DifficultyClass.EASY_MEDIUM, tracker.forecast().jumps().get(0).difficultyClass());
        // The bundled map's old record is not copied into the imported map.
        assertCounts(tracker, 1, 0, 0, 0);
        assertCounts(tracker, 8, 2, 0, 0);

        StatsTracker reloadedSelected = StatsTracker.open(COURSE, file);
        assertEquals(2, reloadedSelected.maps().size());
        assertEquals(imported.id, reloadedSelected.state().selectedMapId);
        assertEquals("Microcosms", reloadedSelected.map().name);

        tracker.selectMap(StatsState.BUILTIN_MAP_ID);
        assertEquals("Submerged", tracker.map().name);
        assertCounts(tracker, 1, 2, 1, 0);

        StatsTracker reloaded = StatsTracker.open(COURSE, file);
        assertEquals(2, reloaded.maps().size());
        assertEquals(StatsState.BUILTIN_MAP_ID, reloaded.state().selectedMapId);
        assertEquals("Submerged", reloaded.map().name);
        assertCounts(reloaded, 1, 2, 1, 0);
        reloaded.selectMap(imported.id);
        assertEquals("Microcosms", reloaded.map().name);
        assertEquals(8, reloaded.map().checkpointCount());
        assertEquals(54, reloaded.map().jumpCount());
    }

    @Test
    public void mapsKeepIndependentCountersDifficultyCurrentCheckpointAndUndo() throws Exception {
        Path file = tempDir.resolve("stats.json");
        StatsTracker tracker = StatsTracker.open(COURSE, file);
        tracker.recordDeath(2);
        tracker.cycleDifficulty(0, true); // Submerged jump 1 Strat: MEDIUM -> HARD

        importNew(tracker, "test_sheet.xlsx");
        String importedId = tracker.map().id;
        assertEquals("Microcosms", tracker.map().name);
        tracker.setCurrentCheckpoint(3);
        tracker.recordDeath(1);
        tracker.setDifficulty(1, false, DifficultyTier.HARD);
        MapState imported = tracker.map();
        assertEquals(3, imported.currentCheckpoint);
        assertEquals(LastAction.Type.DEATH, imported.lastAction.type);
        assertEquals(3, imported.lastAction.checkpoint);
        assertEquals(1, imported.lastAction.jumpIndex);
        assertEquals(DifficultyTier.HARD, imported.jump(3, 1).turnTier);
        assertEquals(1, imported.jump(3, 0).attempts);
        assertEquals(1, imported.jump(3, 0).successes);
        assertEquals(1, imported.jump(3, 1).attempts);
        assertEquals(0, imported.jump(3, 1).successes);

        tracker.selectMap(StatsState.BUILTIN_MAP_ID);
        MapState builtin = tracker.map();
        assertEquals(1, builtin.currentCheckpoint);
        assertEquals(DifficultyTier.HARD, builtin.jump(1, 0).strafeTier);
        assertEquals(DifficultyTier.MEDIUM, builtin.jump(1, 0).turnTier);
        assertEquals(2, builtin.lastAction.jumpIndex);
        assertCounts(tracker, 1, 2, 1, 0);
        assertCounts(tracker, 1, 0, 1, 1);

        StatsTracker reloaded = StatsTracker.open(COURSE, file);
        assertEquals(StatsState.BUILTIN_MAP_ID, reloaded.state().selectedMapId);
        assertEquals("Submerged", reloaded.map().name);
        assertEquals("Submerged", reloaded.maps().get(0).name);
        assertEquals("Microcosms", reloaded.maps().get(1).name);
        reloaded.selectMap(importedId);
        MapState loadedImported = reloaded.map();
        assertEquals("Microcosms", loadedImported.name);
        assertEquals(3, loadedImported.currentCheckpoint);
        assertEquals(LastAction.Type.DEATH, loadedImported.lastAction.type);
        assertEquals(DifficultyTier.HARD, loadedImported.jump(3, 1).turnTier);
        assertEquals(1, loadedImported.jump(3, 0).attempts);
        assertEquals(1, loadedImported.jump(3, 0).successes);
        assertEquals(1, loadedImported.jump(3, 1).attempts);
        assertEquals(0, loadedImported.jump(3, 1).successes);
        assertTrue(reloaded.undoLast());
        assertEquals(0, loadedImported.jump(3, 1).attempts);
        assertEquals(DifficultyTier.HARD, loadedImported.jump(3, 1).turnTier);
        reloaded.selectMap(StatsState.BUILTIN_MAP_ID);
        assertCounts(reloaded, 1, 2, 1, 0);
        assertEquals(DifficultyTier.HARD, reloaded.map().jump(1, 0).strafeTier);
    }

    @Test
    public void reimportingSameMapUpdatesCourseAndKeepsMatchingRecords() throws Exception {
        Path file = tempDir.resolve("stats.json");
        StatsTracker tracker = StatsTracker.open(COURSE, file);

        MapImportResult first = importNew(tracker, "HPK Mini Map v1.xlsx");
        assertFalse(first.updatedExisting());
        assertEquals("Mini Map", first.mapName());
        assertEquals(2, first.checkpointCount());
        assertEquals(3, first.jumpCount());
        String mapId = tracker.map().id;
        assertArrayEquals(new int[]{2, 1},
                tracker.map().course().stream().mapToInt(CheckpointDefinition::jumpCount).toArray());

        tracker.setCurrentCheckpoint(1);
        tracker.recordDeath(1);
        tracker.cycleDifficulty(0, true); // reference NO -> EASY
        tracker.setDifficulty(0, false, DifficultyTier.HARD);
        tracker.setCurrentCheckpoint(2);
        tracker.recordDeath(0);

        MapImportPreview reimport = tracker.prepareImport(fixture("HPK Mini Map v2.xlsx"));
        assertTrue(reimport.existing());
        assertEquals("Mini Map", reimport.mapName());
        assertEquals(3, reimport.checkpointCount());
        assertEquals(6, reimport.jumpCount());
        assertEquals(2, tracker.maps().size());
        assertEquals(3, tracker.map().jumpCount());
        // A duplicate name cannot be overwritten without explicit confirmation.
        assertThrows(IllegalStateException.class, () -> tracker.applyImport(reimport, false));
        assertEquals(2, tracker.maps().size());
        assertEquals(3, tracker.map().jumpCount());
        MapImportResult second = tracker.applyImport(reimport, true);
        assertTrue(second.updatedExisting());
        assertEquals("Mini Map", second.mapName());
        assertEquals(3, second.checkpointCount());
        assertEquals(6, second.jumpCount());
        assertEquals(2, tracker.maps().size());
        MapState updated = tracker.map();
        assertEquals(mapId, updated.id);
        assertEquals("HPK Mini Map", updated.sourceSheet);
        assertEquals("HPK Mini Map v2.xlsx", updated.sourceFileName);
        assertArrayEquals(new int[]{3, 2, 1},
                updated.course().stream().mapToInt(CheckpointDefinition::jumpCount).toArray());
        assertEquals(2, updated.currentCheckpoint);
        assertEquals(LastAction.Type.DEATH, updated.lastAction.type);
        assertEquals(DifficultyTier.EASY, updated.jump(1, 0).strafeTier);
        assertEquals(DifficultyTier.HARD, updated.jump(1, 0).turnTier);
        assertEquals(1, updated.jump(1, 0).attempts);
        assertEquals(1, updated.jump(1, 0).successes);
        assertEquals(DifficultyTier.MEDIUM, updated.jump(1, 1).strafeTier);
        assertEquals(DifficultyTier.EASY, updated.jump(1, 1).turnTier);
        assertEquals(1, updated.jump(1, 1).attempts);
        assertEquals(0, updated.jump(1, 1).successes);
        // Newly added positions start fresh with reference tiers.
        assertEquals(0, updated.jump(1, 2).attempts);
        assertEquals(DifficultyTier.EASY, updated.jump(1, 2).strafeTier);
        assertEquals(DifficultyTier.MEDIUM, updated.jump(1, 2).turnTier);
        assertEquals(1, updated.jump(2, 0).attempts);
        assertEquals(0, updated.jump(2, 0).successes);
        assertEquals(0, updated.jump(2, 1).attempts);
        assertEquals(DifficultyTier.MEDIUM, updated.jump(2, 1).strafeTier);
        assertEquals(DifficultyTier.NO, updated.jump(2, 1).turnTier);
        assertEquals(0, updated.jump(3, 0).attempts);
        // The last action still belongs to checkpoint 2 and remains undoable.
        assertTrue(tracker.undoLast());
        assertEquals(0, updated.jump(2, 0).attempts);
        assertEquals(DifficultyTier.EASY, updated.jump(1, 0).strafeTier);
        assertEquals(DifficultyTier.HARD, updated.jump(1, 0).turnTier);

        StatsTracker reloaded = StatsTracker.open(COURSE, file);
        assertEquals(2, reloaded.maps().size());
        assertEquals(mapId, reloaded.map().id);
        assertEquals(3, reloaded.map().checkpointCount());
        assertEquals(6, reloaded.map().jumpCount());
        assertEquals(DifficultyTier.EASY, reloaded.map().jump(1, 0).strafeTier);
        assertEquals(1, reloaded.map().jump(1, 0).attempts);
    }

    @Test
    public void builtinMapCannotBeDeletedOrEdited() {
        StatsTracker tracker = StatsTracker.open(COURSE, tempDir.resolve("stats.json"));
        assertEquals(1, tracker.maps().size());
        assertThrows(IllegalStateException.class, tracker::deleteSelectedMap);
        assertThrows(IllegalStateException.class, () -> tracker.deleteJump(0));
        assertThrows(IllegalStateException.class, () -> tracker.insertJumpAfter(0, "new jump"));
        assertTrue(tracker.map().builtin);
        assertEquals("Submerged", tracker.map().name);
        assertEquals(122, tracker.map().jumpCount());
        assertEquals(9, tracker.map().checkpoint(1).jumpCount());
        assertEquals(1, tracker.maps().size());
    }

    @Test
    public void importedMapCanBeDeletedAndFallsBackToBuiltin() throws Exception {
        Path file = tempDir.resolve("stats.json");
        StatsTracker tracker = StatsTracker.open(COURSE, file);
        importNew(tracker, "test_sheet.xlsx");
        tracker.recordDeath(1);
        assertEquals("Microcosms", tracker.map().name);
        assertEquals(2, tracker.maps().size());

        tracker.deleteSelectedMap();
        assertTrue(tracker.map().builtin);
        assertEquals(StatsState.BUILTIN_MAP_ID, tracker.state().selectedMapId);
        assertEquals("Submerged", tracker.map().name);
        assertEquals(1, tracker.maps().size());
        assertThrows(IllegalStateException.class, tracker::deleteSelectedMap);

        StatsTracker reloaded = StatsTracker.open(COURSE, file);
        assertEquals(1, reloaded.maps().size());
        assertEquals(StatsState.BUILTIN_MAP_ID, reloaded.state().selectedMapId);
        MapImportResult again = importNew(reloaded, "test_sheet.xlsx");
        assertEquals("Microcosms", again.mapName());
        assertFalse(again.updatedExisting());
        assertEquals(2, reloaded.maps().size());
        assertEquals(0, reloaded.map().jump(1, 0).attempts);
    }

    @Test
    public void deletingJumpRenumbersRemainingJumpsAndMovesTheirStats() throws Exception {
        Path file = tempDir.resolve("stats.json");
        StatsTracker tracker = StatsTracker.open(COURSE, file);
        importNew(tracker, "test_sheet.xlsx");
        tracker.recordDeath(3);
        tracker.setDifficulty(1, true, DifficultyTier.MEDIUM); // b2f: Easy -> custom Medium
        tracker.setDifficulty(2, false, DifficultyTier.HARD);  // chain: Medium -> custom Hard
        MapState map = tracker.map();
        assertEquals(54, map.jumpCount());
        assertEquals(LastAction.Type.DEATH, map.lastAction.type);

        tracker.deleteJump(1); // remove b2f from the middle of CP1

        assertEquals(4, map.checkpoint(1).jumpCount());
        assertEquals(53, map.jumpCount());
        assertEquals(4, tracker.forecast().jumps().size());
        assertEquals("first jump", map.checkpoint(1).jumps().get(0).name());
        assertEquals("chain", map.checkpoint(1).jumps().get(1).name());
        assertEquals("td2slime", map.checkpoint(1).jumps().get(2).name());
        assertEquals("last jump", map.checkpoint(1).jumps().get(3).name());
        for (int i = 0; i < 4; i++) {
            assertEquals(i + 1, map.checkpoint(1).jumps().get(i).index());
        }
        // Remaining jumps keep their own counters, effective tiers and reference tiers.
        assertEquals(1, map.jump(1, 0).attempts);
        assertEquals(1, map.jump(1, 0).successes);
        assertEquals(1, map.jump(1, 1).attempts);
        assertEquals(1, map.jump(1, 1).successes);
        assertEquals(DifficultyTier.HARD, map.jump(1, 1).turnTier);
        assertEquals(DifficultyTier.EASY, map.jump(1, 1).strafeTier);
        assertEquals(DifficultyTier.HARD, tracker.forecast().jumps().get(1).turnTier());
        assertEquals(1, map.jump(1, 2).attempts);
        assertEquals(0, map.jump(1, 2).successes);
        assertEquals(DifficultyClass.MEDIUM_MEDIUM, map.jump(1, 2).difficultyClass());
        assertEquals(0, map.jump(1, 3).attempts);
        assertEquals(DifficultyClass.NO_EASY, map.jump(1, 3).difficultyClass());
        assertNull(map.lastAction);
        assertFalse(tracker.undoLast());

        StatsTracker reloaded = StatsTracker.open(COURSE, file);
        MapState loaded = reloaded.map();
        assertEquals("Microcosms", loaded.name);
        assertEquals(4, loaded.checkpoint(1).jumpCount());
        assertEquals(53, loaded.jumpCount());
        assertEquals("chain", loaded.checkpoint(1).jumps().get(1).name());
        assertEquals(DifficultyTier.HARD, loaded.jump(1, 1).turnTier);
        assertEquals(1, loaded.jump(1, 1).successes);
        assertEquals(0, loaded.jump(1, 2).successes);
        assertNull(loaded.lastAction);
        // CP2 and later checkpoints are untouched; only CP1's jump count changed.
        assertEquals(6, loaded.checkpoint(2).jumpCount());
    }

    @Test
    public void insertingNamedJumpUsesEasyTiersAndShiftsExistingStats() throws Exception {
        Path file = tempDir.resolve("stats.json");
        StatsTracker tracker = StatsTracker.open(COURSE, file);
        importNew(tracker, "test_sheet.xlsx");
        tracker.recordDeath(3);
        tracker.setDifficulty(2, false, DifficultyTier.HARD); // chain: Medium -> Hard
        MapState map = tracker.map();

        tracker.insertJumpAfter(1, "  new   gap  ");

        assertEquals(6, map.checkpoint(1).jumpCount());
        assertEquals(55, map.jumpCount());
        assertEquals(Arrays.asList("first jump", "b2f", "new gap", "chain", "td2slime", "last jump"),
                names(map.checkpoint(1).jumps()));
        JumpDefinition insertedDef = map.checkpoint(1).jumps().get(2);
        assertEquals(3, insertedDef.index());
        assertEquals(DifficultyTier.EASY, insertedDef.strafeTier());
        assertEquals(DifficultyTier.EASY, insertedDef.turnTier());
        assertEquals("", insertedDef.strafeRaw());
        assertEquals("", insertedDef.turnRaw());
        assertEquals(0, insertedDef.sourceRow());
        JumpStats inserted = map.jump(1, 2);
        assertEquals(0, inserted.attempts);
        assertEquals(0, inserted.successes);
        assertEquals(DifficultyTier.EASY, inserted.strafeTier);
        assertEquals(DifficultyTier.EASY, inserted.turnTier);
        assertEquals(DifficultyClass.EASY_EASY, inserted.difficultyClass());
        // Old chain moved from index 2 to 3; its counters and custom tier moved with it.
        assertEquals("chain", map.checkpoint(1).jumps().get(3).name());
        assertEquals(1, map.jump(1, 3).attempts);
        assertEquals(1, map.jump(1, 3).successes);
        assertEquals(DifficultyTier.HARD, map.jump(1, 3).turnTier);
        assertEquals(1, map.jump(1, 4).attempts);
        assertEquals(0, map.jump(1, 4).successes);
        assertEquals(0, map.jump(1, 5).attempts);
        assertNull(map.lastAction);
        assertFalse(tracker.undoLast());
        assertEquals(6, tracker.forecast().jumps().size());
        assertEquals(DifficultyClass.EASY_EASY, tracker.forecast().jumps().get(2).difficultyClass());
        assertEquals(0, tracker.forecast().jumps().get(2).attempts());

        // The last row can also have a jump added after it (at the end of the CP).
        tracker.insertJumpAfter(5, "end jump");
        assertEquals(7, map.checkpoint(1).jumpCount());
        assertEquals(56, map.jumpCount());
        assertEquals("end jump", map.checkpoint(1).jumps().get(6).name());
        assertEquals(DifficultyTier.EASY, map.checkpoint(1).jumps().get(6).strafeTier());
        assertEquals(DifficultyTier.EASY, map.checkpoint(1).jumps().get(6).turnTier());
        assertEquals(0, map.jump(1, 6).attempts);
        assertEquals(0, map.jump(1, 6).successes);

        int countBeforeInvalid = map.jumpCount();
        assertThrows(IllegalArgumentException.class, () -> tracker.insertJumpAfter(0, "   "));
        assertThrows(IllegalArgumentException.class, () -> tracker.insertJumpAfter(0, null));
        assertThrows(IllegalArgumentException.class, () -> tracker.insertJumpAfter(-1, "bad"));
        assertThrows(IllegalArgumentException.class, () -> tracker.insertJumpAfter(7, "bad"));
        assertThrows(IllegalArgumentException.class, () -> tracker.deleteJump(7));
        assertEquals(countBeforeInvalid, map.jumpCount());

        StatsTracker reloaded = StatsTracker.open(COURSE, file);
        MapState loaded = reloaded.map();
        assertEquals(7, loaded.checkpoint(1).jumpCount());
        assertEquals(56, loaded.jumpCount());
        assertEquals("new gap", loaded.checkpoint(1).jumps().get(2).name());
        assertEquals("end jump", loaded.checkpoint(1).jumps().get(6).name());
        assertEquals(DifficultyClass.EASY_EASY, loaded.jump(1, 2).difficultyClass());
        assertEquals(0, loaded.jump(1, 2).attempts);
        assertEquals(DifficultyTier.HARD, loaded.jump(1, 3).turnTier);
        assertEquals(1, loaded.jump(1, 3).successes);
    }

    @Test
    public void lastRemainingJumpInCheckpointCannotBeDeleted() throws Exception {
        StatsTracker tracker = StatsTracker.open(COURSE, tempDir.resolve("stats.json"));
        importNew(tracker, "HPK Mini Map v1.xlsx");
        tracker.setCurrentCheckpoint(2);
        assertEquals(1, tracker.map().checkpoint(2).jumpCount());
        assertThrows(IllegalStateException.class, () -> tracker.deleteJump(0));
        assertEquals(1, tracker.map().checkpoint(2).jumpCount());
        assertEquals(3, tracker.map().jumpCount());
        // The two-jump checkpoint still allows a deletion.
        tracker.setCurrentCheckpoint(1);
        tracker.deleteJump(0);
        assertEquals(1, tracker.map().checkpoint(1).jumpCount());
        assertEquals(2, tracker.map().jumpCount());
        assertEquals("jump B", tracker.map().checkpoint(1).jumps().get(0).name());
    }

    @Test
    public void corruptFileIsBackedUpAndNormalizationRepairsCounts() throws IOException {
        Path file = tempDir.resolve("stats.json");
        Files.write(file, "{ this is not valid JSON".getBytes(StandardCharsets.UTF_8));
        StatsState loaded = StatsStore.load(file, COURSE);
        assertEquals(1, loaded.selectedMap().currentCheckpoint);
        assertEquals(0, loaded.selectedMap().jump(1, 0).attempts);
        File[] files = tempDir.toFile().listFiles();
        int backups = 0;
        if (files != null) {
            for (File candidate : files) {
                if (candidate.getName().contains(".broken-")) {
                    backups++;
                }
            }
        }
        assertEquals(1, backups);

        MapState damaged = MapState.fresh(COURSE, true, StatsState.BUILTIN_MAP_ID);
        damaged.currentCheckpoint = 999;
        damaged.jump(1, 0).attempts = -5;
        damaged.jump(1, 1).attempts = 2;
        damaged.jump(1, 1).successes = 99;
        damaged.jump(1, 2).attempts = 3;
        damaged.jump(1, 2).successes = -2;
        damaged.lastAction = new LastAction(LastAction.Type.DEATH, 1, 100);
        damaged.normalize();
        assertEquals(16, damaged.currentCheckpoint);
        assertEquals(0, damaged.jump(1, 0).attempts);
        assertEquals(2, damaged.jump(1, 1).attempts);
        assertEquals(2, damaged.jump(1, 1).successes);
        assertEquals(0, damaged.jump(1, 2).successes);
        assertNonNull(damaged.jump(1, 0).strafeTier);
        assertNonNull(damaged.jump(1, 0).turnTier);
        assertNull(damaged.lastAction);

        MapState shortList = MapState.fresh(COURSE, true, StatsState.BUILTIN_MAP_ID);
        shortList.stats(8).jumps.remove(5);
        shortList.normalize();
        assertEquals(10, shortList.stats(8).jumps.size());
        assertNonNull(shortList.stats(8).jumps.get(9).strafeTier);
    }

    private MapImportResult importNew(StatsTracker tracker, String resourceName) throws Exception {
        MapImportPreview preview = tracker.prepareImport(fixture(resourceName));
        assertFalse(preview.existing());
        return tracker.applyImport(preview, false);
    }

    private static java.util.List<String> names(java.util.List<JumpDefinition> jumps) {
        java.util.List<String> result = new java.util.ArrayList<String>();
        for (JumpDefinition jump : jumps) {
            result.add(jump.name());
        }
        return result;
    }

    private File fixture(String resourceName) throws IOException {
        Path target = tempDir.resolve(resourceName);
        try (InputStream in = StatsTrackerTest.class.getResourceAsStream(
                "/workbooks/" + resourceName)) {
            assertNotNull("Missing test fixture " + resourceName, in);
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return target.toFile();
    }

    private static void assertCounts(
            StatsTracker tracker, int cp, int jumpIndex, long attempts, long successes
    ) {
        JumpStats stats = tracker.map().jump(cp, jumpIndex);
        assertEquals("attempts CP " + cp + " #" + (jumpIndex + 1), attempts, stats.attempts);
        assertEquals("successes CP " + cp + " #" + (jumpIndex + 1), successes, stats.successes);
    }

    private static void assertNonNull(Object value) {
        assertTrue(value != null);
    }
}
