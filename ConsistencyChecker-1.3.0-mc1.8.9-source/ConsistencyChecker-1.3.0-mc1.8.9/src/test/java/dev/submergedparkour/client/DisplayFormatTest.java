package dev.submergedparkour.client;

import dev.submergedparkour.model.DifficultyTier;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

public class DisplayFormatTest {
    @Test
    public void fourDifficultyTiersUseTheRequestedColours() {
        assertEquals(0xFF74B9FF, DisplayFormat.difficultyColor(DifficultyTier.NO));
        assertEquals(0xFF8AE6B4, DisplayFormat.difficultyColor(DifficultyTier.EASY));
        assertEquals(0xFFF0D286, DisplayFormat.difficultyColor(DifficultyTier.MEDIUM));
        assertEquals(0xFFFF7D88, DisplayFormat.difficultyColor(DifficultyTier.HARD));
        // Medium must use the yellow tint, not the orange probability tint.
        assertNotEquals(DisplayFormat.COLOR_ORANGE, DisplayFormat.difficultyColor(DifficultyTier.MEDIUM));
    }
}
