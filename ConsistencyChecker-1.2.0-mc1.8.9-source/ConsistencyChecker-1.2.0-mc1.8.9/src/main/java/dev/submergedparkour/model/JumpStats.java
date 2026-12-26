package dev.submergedparkour.model;

/** Mutable counts for one jump; saved in JSON and only touched on the client thread. */
public final class JumpStats {
    public long attempts;
    public long successes;
    /** Effective (click-adjustable) Strat tier; null only before state normalization. */
    public DifficultyTier strafeTier;
    /** Effective (click-adjustable) Turn tier; null only before state normalization. */
    public DifficultyTier turnTier;

    public JumpStats() {
    }

    public JumpStats(long attempts, long successes) {
        this.attempts = attempts;
        this.successes = successes;
    }

    public DifficultyClass difficultyClass() {
        return DifficultyClass.of(strafeTier, turnTier);
    }

    public boolean isEmpty() {
        return attempts == 0 && successes == 0;
    }
}
