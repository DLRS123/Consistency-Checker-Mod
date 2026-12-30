package dev.submergedparkour.model;

import org.junit.Test;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class CourseDataTest {
    @Test
    public void builtinWorkbookImportHasSixteenCheckpointsAnd122Jumps() {
        CourseData course = CourseData.builtin();

        assertEquals("Submerged", course.map());
        assertEquals("HPK Submerged", course.sourceSheet());
        assertEquals(16, course.checkpointCount());
        assertEquals(122, course.jumpCount());
        assertEquals(
                Arrays.asList(9, 7, 9, 9, 7, 6, 8, 10, 4, 8, 8, 8, 8, 6, 7, 8),
                course.checkpoints().stream()
                        .map(CheckpointDefinition::jumpCount)
                        .collect(Collectors.toList())
        );
        for (int cp = 1; cp <= 16; cp++) {
            CheckpointDefinition definition = course.checkpoint(cp);
            assertEquals(cp, definition.number());
            for (int j = 0; j < definition.jumpCount(); j++) {
                assertEquals(j + 1, definition.jumps().get(j).index());
            }
        }
    }

    @Test
    public void referenceTierCountsUseTheFourTierVocabulary() {
        Map<DifficultyClass, Integer> counts = new EnumMap<>(DifficultyClass.class);
        for (CheckpointDefinition cp : CourseData.builtin().checkpoints()) {
            for (JumpDefinition jump : cp.jumps()) {
                counts.merge(jump.difficultyClass(), 1, Integer::sum);
            }
        }
        assertEquals(26, counts.get(DifficultyClass.MEDIUM_MEDIUM).intValue());
        assertEquals(9, counts.get(DifficultyClass.MEDIUM_NO).intValue());
        assertEquals(1, counts.get(DifficultyClass.MEDIUM_EASY).intValue());
        assertEquals(48, counts.get(DifficultyClass.EASY_MEDIUM).intValue());
        assertEquals(20, counts.get(DifficultyClass.EASY_NO).intValue());
        assertEquals(6, counts.get(DifficultyClass.NO_MEDIUM).intValue());
        assertEquals(12, counts.get(DifficultyClass.NO_NO).intValue());
        for (DifficultyClass difficultyClass : DifficultyClass.values()) {
            if (difficultyClass.strafe() == DifficultyTier.HARD
                    || difficultyClass.turn() == DifficultyTier.HARD
                    || difficultyClass == DifficultyClass.NO_EASY
                    || difficultyClass == DifficultyClass.EASY_EASY) {
                assertEquals(0, counts.getOrDefault(difficultyClass, 0).intValue());
            }
        }
        assertEquals(122, counts.values().stream().mapToInt(Integer::intValue).sum());
    }

    @Test
    public void sampleRowsPreserveJumpNamesRawTagsAndTierClassification() {
        JumpDefinition p2cake = CourseData.builtin().checkpoint(1).jumps().get(0);
        assertEquals("p2cake", p2cake.name());
        assertEquals("wad", p2cake.strafeRaw());
        assertEquals("smooth", p2cake.turnRaw());
        assertEquals(DifficultyTier.MEDIUM, p2cake.strafeTier());
        assertEquals(DifficultyTier.MEDIUM, p2cake.turnTier());
        assertEquals(2, p2cake.sourceRow());

        JumpDefinition slime = CourseData.builtin().checkpoint(1).jumps().get(2);
        assertEquals("slime", slime.name());
        assertEquals("2t, wad 1t after slime", slime.strafeRaw());
        assertEquals("late, free", slime.turnRaw());
        assertEquals(DifficultyClass.MEDIUM_EASY, slime.difficultyClass());

        JumpDefinition blankH = CourseData.builtin().checkpoint(1).jumps().get(7);
        assertEquals("fence bfly", blankH.name());
        assertEquals("wdwa", blankH.strafeRaw());
        assertEquals("", blankH.turnRaw());
        assertEquals(DifficultyTier.MEDIUM, blankH.strafeTier());
        // "everything else" in column H includes blank cells.
        assertEquals(DifficultyTier.MEDIUM, blankH.turnTier());

        assertEquals(10, CourseData.builtin().checkpoint(8).jumpCount());
        assertEquals("last jump", CourseData.builtin().checkpoint(16).jumps().get(7).name());
        assertEquals("no", CourseData.builtin().checkpoint(10).jumps().get(7).turnRaw());
        assertEquals(DifficultyTier.NO, CourseData.builtin().checkpoint(10).jumps().get(7).turnTier());
    }

    @Test
    public void checkpointLookupRejectsInvalidNumbers() {
        assertThrows(IllegalArgumentException.class, () -> CourseData.builtin().checkpoint(0));
        assertThrows(IllegalArgumentException.class, () -> CourseData.builtin().checkpoint(17));
    }

    @Test
    public void everyJumpHasUsableConfiguration() {
        for (CheckpointDefinition cp : CourseData.builtin().checkpoints()) {
            for (JumpDefinition jump : cp.jumps()) {
                assertNotNull(jump.name());
                assertNotNull(jump.strafeTier());
                assertNotNull(jump.turnTier());
                assertNotNull(jump.strafeRaw());
                assertNotNull(jump.turnRaw());
                assertTrue(jump.sourceRow() > 1);
            }
        }
    }
}
