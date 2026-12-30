package dev.submergedparkour.client;

import dev.submergedparkour.model.DifficultyTier;

import java.util.Locale;

/** Locale-independent display helpers shared by the table and overlay chart. */
public final class DisplayFormat {
    public static final int COLOR_TEXT = 0xFFEAF2F8;
    public static final int COLOR_MUTED = 0xFF91A7B8;
    public static final int COLOR_FAINT = 0xFF61788B;
    public static final int COLOR_CYAN = 0xFF55E4F2;
    public static final int COLOR_GREEN = 0xFF8AE6B4;
    public static final int COLOR_AMBER = 0xFFF0D286;
    public static final int COLOR_ORANGE = 0xFFFFB171;
    public static final int COLOR_RED = 0xFFFF7D88;
    public static final int COLOR_BLUE = 0xFF74B9FF;

    private DisplayFormat() {
    }

    /**
     * Keeps very small checkpoint-clear products informative instead of
     * rounding every tiny forecast to "0.0%".
     */
    public static String percent(double probability) {
        double safe = Double.isFinite(probability) ? Math.max(0.0, probability) : 0.0;
        double value = safe * 100.0;
        if (value >= 10.0) {
            return String.format(Locale.ROOT, "%.1f%%", value);
        }
        if (value >= 1.0) {
            return String.format(Locale.ROOT, "%.2f%%", value);
        }
        if (value >= 0.1) {
            return String.format(Locale.ROOT, "%.3f%%", value);
        }
        if (value > 0.0) {
            return String.format(Locale.ROOT, "%.4f%%", value);
        }
        return "0.000%";
    }

    public static String observedPercent(double probability) {
        if (Double.isNaN(probability)) {
            return "-";
        }
        return String.format(Locale.ROOT, "%.1f%%", probability * 100.0);
    }

    public static String count(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    public static int probabilityColor(double probability) {
        if (probability >= 0.75) {
            return COLOR_GREEN;
        }
        if (probability >= 0.50) {
            return COLOR_AMBER;
        }
        if (probability >= 0.25) {
            return COLOR_ORANGE;
        }
        return COLOR_RED;
    }

    /** Difficulty-cell colours: No blue, Easy green, Medium yellow, Hard red. */
    public static int difficultyColor(DifficultyTier tier) {
        switch (tier) {
            case NO:
                return COLOR_BLUE;
            case EASY:
                return COLOR_GREEN;
            case MEDIUM:
                return COLOR_AMBER;
            case HARD:
                return COLOR_RED;
            default:
                return COLOR_TEXT;
        }
    }
}
