package dev.submergedparkour.model;

/**
 * Immutable per-jump forecast.
 *
 * observedRate: successes / attempts, or NaN when there is no sample.
 * priorSuccess: difficulty-only prior for this combined class.
 * categoryMean: prior after borrowing the other jumps of the same class.
 * nextSuccess: posterior-predictive success probability for the next arrival.
 * arrivalBefore: probability of reaching this jump on the next attempt.
 * arrivalAfter: probability of also passing this jump.
 */
public final class JumpForecast {
    private final JumpDefinition definition;
    private final DifficultyTier strafeTier;
    private final DifficultyTier turnTier;
    private final long attempts;
    private final long successes;
    private final double observedRate;
    private final double priorSuccess;
    private final double categoryMean;
    private final double nextSuccess;
    private final double arrivalBefore;
    private final double arrivalAfter;

    public JumpForecast(
            JumpDefinition definition,
            DifficultyTier strafeTier,
            DifficultyTier turnTier,
            long attempts,
            long successes,
            double observedRate,
            double priorSuccess,
            double categoryMean,
            double nextSuccess,
            double arrivalBefore,
            double arrivalAfter
    ) {
        this.definition = definition;
        this.strafeTier = strafeTier;
        this.turnTier = turnTier;
        this.attempts = attempts;
        this.successes = successes;
        this.observedRate = observedRate;
        this.priorSuccess = priorSuccess;
        this.categoryMean = categoryMean;
        this.nextSuccess = nextSuccess;
        this.arrivalBefore = arrivalBefore;
        this.arrivalAfter = arrivalAfter;
    }

    public JumpDefinition definition() {
        return definition;
    }

    /** Effective Strat tier after player adjustments. */
    public DifficultyTier strafeTier() {
        return strafeTier;
    }

    /** Effective Turn tier after player adjustments. */
    public DifficultyTier turnTier() {
        return turnTier;
    }

    public DifficultyClass difficultyClass() {
        return DifficultyClass.of(strafeTier, turnTier);
    }

    public boolean strafeIsCustom() {
        return strafeTier != definition.strafeTier();
    }

    public boolean turnIsCustom() {
        return turnTier != definition.turnTier();
    }

    public long attempts() {
        return attempts;
    }

    public long successes() {
        return successes;
    }

    public double observedRate() {
        return observedRate;
    }

    public double priorSuccess() {
        return priorSuccess;
    }

    public double categoryMean() {
        return categoryMean;
    }

    public double nextSuccess() {
        return nextSuccess;
    }

    public double arrivalBefore() {
        return arrivalBefore;
    }

    public double arrivalAfter() {
        return arrivalAfter;
    }
}
