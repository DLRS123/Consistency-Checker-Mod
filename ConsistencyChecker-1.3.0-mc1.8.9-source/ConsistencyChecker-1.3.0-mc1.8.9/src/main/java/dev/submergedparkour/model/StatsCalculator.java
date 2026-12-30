package dev.submergedparkour.model;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Pure forecast logic.  There is no wall-clock time, I/O or Minecraft UI in
 * this class, which also makes it directly unit-testable.
 *
 * <p>For a jump i in combined difficulty class c (using the effective,
 * player-adjustable Strat/Turn tiers), let S_c and N_c be totals
 * over every recorded jump in all checkpoints.  The target jump is removed
 * from those totals so it is never counted twice:</p>
 *
 * <pre>
 *   θ_c = (m·prior_c + (S_c - s_i)) / (m + (N_c - n_i))
 *   p_i = (λ·θ_c + s_i) / (λ + n_i)
 * </pre>
 *
 * <p>This is the posterior mean of a two-level Beta/Binomial model: m is
 * the number of pseudo-attempts behind the difficulty prior, and λ is the
 * number of pseudo-attempts behind the class mean for each jump.  Outcomes
 * from other checkpoints calibrate future jumps of the same class, while a
 * jump's own record adjusts its forecast away from the class mean.</p>
 */
public final class StatsCalculator {
    public static final double BASE_PRIOR = 0.985;
    // The first three tiers keep the v1 factor values under their new names.
    public static final double STRAFE_NO_FACTOR = 0.985;
    public static final double STRAFE_EASY_FACTOR = 0.88;
    public static final double STRAFE_MEDIUM_FACTOR = 0.64;
    public static final double STRAFE_HARD_FACTOR = 0.45;
    public static final double TURN_NO_FACTOR = 0.985;
    public static final double TURN_EASY_FACTOR = 0.88;
    public static final double TURN_MEDIUM_FACTOR = 0.66;
    public static final double TURN_HARD_FACTOR = 0.45;

    /** Pseudo-attempts behind the difficulty-only class prior. */
    public static final double CATEGORY_PRIOR_ATTEMPTS = 12.0;
    /** Pseudo-attempts behind the category mean for an individual jump. */
    public static final double JUMP_PRIOR_ATTEMPTS = 4.0;

    private StatsCalculator() {
    }

    public static double strafeFactor(DifficultyTier tier) {
        switch (tier) {
            case NO:
                return STRAFE_NO_FACTOR;
            case EASY:
                return STRAFE_EASY_FACTOR;
            case MEDIUM:
                return STRAFE_MEDIUM_FACTOR;
            case HARD:
                return STRAFE_HARD_FACTOR;
            default:
                throw new IllegalArgumentException("Unknown tier: " + tier);
        }
    }

    public static double turnFactor(DifficultyTier tier) {
        switch (tier) {
            case NO:
                return TURN_NO_FACTOR;
            case EASY:
                return TURN_EASY_FACTOR;
            case MEDIUM:
                return TURN_MEDIUM_FACTOR;
            case HARD:
                return TURN_HARD_FACTOR;
            default:
                throw new IllegalArgumentException("Unknown tier: " + tier);
        }
    }

    /** Initial success-probability guess for a combined class. */
    public static double priorSuccess(DifficultyClass difficultyClass) {
        return BASE_PRIOR
                * strafeFactor(difficultyClass.strafe())
                * turnFactor(difficultyClass.turn());
    }

    public static double priorSuccess(DifficultyTier strafe, DifficultyTier turn) {
        return priorSuccess(DifficultyClass.of(strafe, turn));
    }

    /**
     * Forecasts every jump of one checkpoint.  Only that checkpoint's jumps
     * are returned to the caller, even though matching-class records from
     * other checkpoints contribute implicitly to the class estimate.
     */
    public static CheckpointForecast forecast(MapState map, int checkpoint) {
        CheckpointDefinition definition = map.checkpoint(checkpoint);

        Map<DifficultyClass, Totals> totals = new EnumMap<>(DifficultyClass.class);
        for (DifficultyClass difficultyClass : DifficultyClass.values()) {
            totals.put(difficultyClass, new Totals());
        }
        for (CheckpointDefinition cp : map.course) {
            for (JumpDefinition jump : cp.jumps()) {
                JumpStats observed = map.jump(cp.number(), jump.index() - 1);
                Totals classTotals = totals.get(observed.difficultyClass());
                classTotals.successes += observed.successes;
                classTotals.attempts += observed.attempts;
            }
        }

        List<JumpForecast> forecasts = new ArrayList<>(definition.jumpCount());
        double reach = 1.0;
        for (JumpDefinition jump : definition.jumps()) {
            JumpStats observed = map.jump(checkpoint, jump.index() - 1);
            DifficultyClass difficultyClass = observed.difficultyClass();
            Totals classTotals = totals.get(difficultyClass);
            double prior = priorSuccess(difficultyClass);

            double otherSuccesses = Math.max(0.0, classTotals.successes - observed.successes);
            double otherAttempts = Math.max(0.0, classTotals.attempts - observed.attempts);
            double categoryMean = (CATEGORY_PRIOR_ATTEMPTS * prior + otherSuccesses)
                    / (CATEGORY_PRIOR_ATTEMPTS + otherAttempts);
            double nextSuccess = (JUMP_PRIOR_ATTEMPTS * categoryMean + observed.successes)
                    / (JUMP_PRIOR_ATTEMPTS + observed.attempts);
            nextSuccess = clampProbability(nextSuccess);

            double observedRate = observed.attempts == 0
                    ? Double.NaN
                    : (double) observed.successes / (double) observed.attempts;
            double arrivalBefore = reach;
            double arrivalAfter = reach * nextSuccess;
            forecasts.add(new JumpForecast(
                    jump,
                    observed.strafeTier,
                    observed.turnTier,
                    observed.attempts,
                    observed.successes,
                    observedRate,
                    prior,
                    categoryMean,
                    nextSuccess,
                    arrivalBefore,
                    arrivalAfter
            ));
            reach = arrivalAfter;
        }
        return new CheckpointForecast(checkpoint, forecasts, reach);
    }

    /** Same computation as the last jump's arrivalAfter, exposed for tests/callers. */
    public static double nextClearProbability(MapState map, int checkpoint) {
        return forecast(map, checkpoint).nextClearProbability();
    }

    private static double clampProbability(double value) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.max(1.0e-9, Math.min(1.0 - 1.0e-9, value));
    }

    private static final class Totals {
        long successes;
        long attempts;
    }
}
