package dev.submergedparkour.model;

/** Selectable difficulty tiers for both the Strat and Turn columns, easiest first. */
public enum DifficultyTier {
    NO,
    EASY,
    MEDIUM,
    HARD;

    /** Click order used by the difficulty cells: No -> Easy -> Medium -> Hard -> No. */
    public DifficultyTier next() {
        DifficultyTier[] tiers = values();
        return tiers[(ordinal() + 1) % tiers.length];
    }
}
