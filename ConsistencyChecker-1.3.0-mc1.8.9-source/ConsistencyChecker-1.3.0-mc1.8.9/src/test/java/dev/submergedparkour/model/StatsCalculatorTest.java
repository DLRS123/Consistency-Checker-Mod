package dev.submergedparkour.model;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class StatsCalculatorTest {
    private static final CourseData COURSE = CourseData.builtin();

    @Test
    public void freshStateUsesDifficultyPriorAndStartsArrivalsAtOneHundredPercent() {
        MapState map = MapState.fresh(COURSE, true, StatsState.BUILTIN_MAP_ID);
        CheckpointForecast forecast = StatsCalculator.forecast(map, 1);

        assertEquals(9, forecast.jumps().size());
        assertEquals(1.0, forecast.jumps().get(0).arrivalBefore(), 1.0e-12);
        double reach = 1.0;
        for (JumpForecast jump : forecast.jumps()) {
            assertEquals(jump.definition().difficultyClass(), jump.difficultyClass());
            assertEquals(jump.definition().strafeTier(), jump.strafeTier());
            assertEquals(jump.definition().turnTier(), jump.turnTier());
            double expectedPrior = StatsCalculator.priorSuccess(jump.difficultyClass());
            assertEquals(expectedPrior, jump.nextSuccess(), 1.0e-12);
            assertEquals(expectedPrior, jump.priorSuccess(), 1.0e-12);
            assertEquals(expectedPrior, jump.categoryMean(), 1.0e-12);
            assertEquals(reach, jump.arrivalBefore(), 1.0e-12);
            assertEquals(reach * expectedPrior, jump.arrivalAfter(), 1.0e-12);
            assertTrue(Double.isNaN(jump.observedRate()));
            assertEquals(0, jump.attempts());
            assertEquals(0, jump.successes());
            reach *= expectedPrior;
        }
        assertEquals(reach, forecast.nextClearProbability(), 1.0e-12);
    }

    @Test
    public void difficultyPriorIsTheProductOfItsTwoTierFactors() {
        assertEquals(0.985 * 0.985 * 0.985,
                StatsCalculator.priorSuccess(DifficultyTier.NO, DifficultyTier.NO), 1.0e-15);
        assertEquals(0.985 * 0.64 * 0.66,
                StatsCalculator.priorSuccess(DifficultyTier.MEDIUM, DifficultyTier.MEDIUM), 1.0e-15);
        assertEquals(0.985 * 0.88 * 0.66,
                StatsCalculator.priorSuccess(DifficultyTier.EASY, DifficultyTier.MEDIUM), 1.0e-15);
        assertEquals(0.985 * 0.45 * 0.45,
                StatsCalculator.priorSuccess(DifficultyTier.HARD, DifficultyTier.HARD), 1.0e-15);
        assertTrue(StatsCalculator.priorSuccess(DifficultyTier.MEDIUM, DifficultyTier.MEDIUM)
                < StatsCalculator.priorSuccess(DifficultyTier.EASY, DifficultyTier.MEDIUM));
        assertTrue(StatsCalculator.priorSuccess(DifficultyTier.EASY, DifficultyTier.MEDIUM)
                < StatsCalculator.priorSuccess(DifficultyTier.NO, DifficultyTier.NO));
        assertTrue(StatsCalculator.priorSuccess(DifficultyTier.HARD, DifficultyTier.HARD)
                < StatsCalculator.priorSuccess(DifficultyTier.MEDIUM, DifficultyTier.MEDIUM));
        assertEquals(16, DifficultyClass.values().length);
    }

    @Test
    public void otherJumpsInSameClassCalibrateTargetWithoutDoubleCountingTarget() {
        MapState map = MapState.fresh(COURSE, true, StatsState.BUILTIN_MAP_ID);
        JumpDefinition targetDef = COURSE.checkpoint(1).jumps().get(0); // reference MEDIUM x MEDIUM
        JumpDefinition peerDef = COURSE.checkpoint(1).jumps().get(3);   // same reference class
        assertEquals(DifficultyClass.MEDIUM_MEDIUM, targetDef.difficultyClass());
        assertEquals(DifficultyClass.MEDIUM_MEDIUM, peerDef.difficultyClass());

        // Put only these two jumps in the history, both in reference MEDIUM x MEDIUM.
        JumpStats target = map.jump(1, 0);
        target.attempts = 10;
        target.successes = 5;
        JumpStats peer = map.jump(1, 3);
        peer.attempts = 30;
        peer.successes = 27;

        double prior = StatsCalculator.priorSuccess(DifficultyClass.MEDIUM_MEDIUM);
        double expectedCategoryMean = (12.0 * prior + 27.0) / (12.0 + 30.0);
        double expectedTarget = (4.0 * expectedCategoryMean + 5.0) / (4.0 + 10.0);

        JumpForecast forecast = StatsCalculator.forecast(map, 1).jumps().get(0);
        assertEquals(expectedCategoryMean, forecast.categoryMean(), 1.0e-12);
        assertEquals(expectedTarget, forecast.nextSuccess(), 1.0e-12);
        assertEquals(prior, forecast.priorSuccess(), 1.0e-12);
        assertEquals(0.5, forecast.observedRate(), 1.0e-12);
        assertEquals(10, forecast.attempts());
        assertEquals(5, forecast.successes());
        assertTrue("strong peer record should raise target forecast", forecast.nextSuccess() > prior);

        // The peer's own forecast excludes its own 27 successes from the class mean.
        JumpForecast peerForecast = StatsCalculator.forecast(map, 1).jumps().get(3);
        double peerCategoryMean = (12.0 * prior + 5.0) / (12.0 + 10.0);
        double peerExpected = (4.0 * peerCategoryMean + 27.0) / (4.0 + 30.0);
        assertEquals(peerCategoryMean, peerForecast.categoryMean(), 1.0e-12);
        assertEquals(peerExpected, peerForecast.nextSuccess(), 1.0e-12);
    }

    @Test
    public void recordsFromOtherCheckpointsInformMatchingClassesButDoNotLeakRows() {
        MapState map = MapState.fresh(COURSE, true, StatsState.BUILTIN_MAP_ID);
        CheckpointForecast cp1 = StatsCalculator.forecast(map, 1);
        JumpDefinition cp1First = COURSE.checkpoint(1).jumps().get(0);

        // Find a reference MEDIUM x MEDIUM jump in another checkpoint.
        CheckpointDefinition otherCheckpoint = COURSE.checkpoints().stream()
                .filter(cp -> cp.number() != 1)
                .filter(cp -> cp.jumps().stream()
                        .anyMatch(jump -> jump.difficultyClass() == cp1First.difficultyClass()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("expected another checkpoint with MEDIUM x MEDIUM"));
        JumpDefinition other = otherCheckpoint.jumps().stream()
                .filter(jump -> jump.difficultyClass() == cp1First.difficultyClass())
                .findFirst()
                .orElseThrow(() -> new AssertionError("expected a MEDIUM x MEDIUM jump in that checkpoint"));
        JumpStats otherStats = map.jump(otherCheckpoint.number(), other.index() - 1);
        otherStats.attempts = 40;
        otherStats.successes = 0;

        CheckpointForecast cp1After = StatsCalculator.forecast(map, 1);
        JumpForecast firstAfter = cp1After.jumps().get(0);
        assertTrue("bad outcomes in the same class should lower a new jump's estimate",
                firstAfter.categoryMean() < cp1.jumps().get(0).nextSuccess());
        assertEquals(cp1First.difficultyClass(), firstAfter.definition().difficultyClass());
        assertEquals(9, cp1After.jumps().size());
        assertEquals(9, cp1After.jumps().stream()
                .filter(row -> row.definition().index() >= 1 && row.definition().index() <= 9)
                .count());
        assertTrue("forecast rows are limited to the requested checkpoint",
                cp1After.jumps().stream().noneMatch(row -> row.definition().sourceRow() == other.sourceRow()));
    }

    @Test
    public void arrivalsMultiplyPreviousNextSuccessProbabilitiesAndPredictClear() {
        MapState map = MapState.fresh(COURSE, true, StatsState.BUILTIN_MAP_ID);
        // Equivalent to manually reporting a death on jump 4:
        // jumps 1..3 succeed, jump 4 fails.
        for (int i = 0; i <= 3; i++) {
            JumpStats stats = map.jump(1, i);
            stats.attempts++;
            if (i < 3) {
                stats.successes++;
            }
        }

        CheckpointForecast forecast = StatsCalculator.forecast(map, 1);
        double arrival = 1.0;
        for (JumpForecast jump : forecast.jumps()) {
            assertEquals(arrival, jump.arrivalBefore(), 1.0e-12);
            arrival *= jump.nextSuccess();
            assertEquals(arrival, jump.arrivalAfter(), 1.0e-12);
        }
        assertEquals(arrival, forecast.nextClearProbability(), 1.0e-12);
        assertEquals(1.0, forecast.jumps().get(0).observedRate(), 1.0e-12);
        assertEquals(0.0, forecast.jumps().get(3).observedRate(), 1.0e-12);
        assertTrue(forecast.nextClearProbability() > 0.0);
        assertTrue(forecast.nextClearProbability() < 1.0);
    }

    @Test
    public void asDataAccumulatesForecastTracksObservedOutcomeRatherThanStayingAtPrior() {
        MapState map = MapState.fresh(COURSE, true, StatsState.BUILTIN_MAP_ID);
        JumpForecast before = StatsCalculator.forecast(map, 1).jumps().get(0);
        JumpStats first = map.jump(1, 0);
        first.attempts = 200;
        first.successes = 180;
        JumpForecast after = StatsCalculator.forecast(map, 1).jumps().get(0);

        assertEquals(0.9, after.observedRate(), 1.0e-12);
        assertTrue(after.nextSuccess() > before.nextSuccess());
        assertTrue(after.nextSuccess() < 0.9);
        assertTrue(Math.abs(after.nextSuccess() - 0.9) < 0.05);
    }

    @Test
    public void hardAdjustmentStartsFromFourTierCycleAndLowersForecastImmediately() {
        assertEquals(DifficultyTier.EASY, DifficultyTier.NO.next());
        assertEquals(DifficultyTier.MEDIUM, DifficultyTier.EASY.next());
        assertEquals(DifficultyTier.HARD, DifficultyTier.MEDIUM.next());
        assertEquals(DifficultyTier.NO, DifficultyTier.HARD.next());

        MapState map = MapState.fresh(COURSE, true, StatsState.BUILTIN_MAP_ID);
        int row = 4; // CP1 jump 5, reference No x No
        JumpForecast before = StatsCalculator.forecast(map, 1).jumps().get(row);
        double beforeClear = StatsCalculator.nextClearProbability(map, 1);
        assertEquals(DifficultyClass.NO_NO, before.difficultyClass());
        assertEquals(DifficultyClass.NO_NO, before.definition().difficultyClass());

        map.jump(1, row).strafeTier = DifficultyTier.HARD;
        CheckpointForecast afterStrat = StatsCalculator.forecast(map, 1);
        JumpForecast after = afterStrat.jumps().get(row);
        assertEquals(DifficultyClass.HARD_NO, after.difficultyClass());
        assertEquals(StatsCalculator.priorSuccess(DifficultyClass.HARD_NO), after.priorSuccess(), 1.0e-12);
        assertTrue(after.strafeIsCustom());
        assertFalse(after.turnIsCustom());
        assertTrue(after.nextSuccess() < before.nextSuccess());
        assertTrue(afterStrat.nextClearProbability() < beforeClear);
        assertEquals(DifficultyClass.NO_NO, after.definition().difficultyClass());

        map.jump(1, row).turnTier = DifficultyTier.HARD;
        CheckpointForecast afterBoth = StatsCalculator.forecast(map, 1);
        JumpForecast both = afterBoth.jumps().get(row);
        assertEquals(DifficultyClass.HARD_HARD, both.difficultyClass());
        assertTrue(both.turnIsCustom());
        assertTrue(both.nextSuccess() < after.nextSuccess());
        assertTrue(afterBoth.nextClearProbability() < afterStrat.nextClearProbability());
    }

    @Test
    public void adjustedClassesMoveJumpsBetweenPoolsAcrossCheckpoints() {
        MapState map = MapState.fresh(COURSE, true, StatsState.BUILTIN_MAP_ID);
        CheckpointForecast fresh = StatsCalculator.forecast(map, 1);
        JumpDefinition targetDef = COURSE.checkpoint(1).jumps().get(0);
        JumpDefinition peerDef = COURSE.checkpoint(1).jumps().get(3);
        JumpDefinition untouchedPeerDef = COURSE.checkpoint(1).jumps().get(7);
        assertEquals(DifficultyClass.MEDIUM_MEDIUM, targetDef.difficultyClass());
        assertEquals(DifficultyClass.MEDIUM_MEDIUM, peerDef.difficultyClass());
        assertEquals(DifficultyClass.MEDIUM_MEDIUM, untouchedPeerDef.difficultyClass());

        // Move target and peer from MEDIUM x MEDIUM to HARD x MEDIUM.
        map.jump(1, 0).strafeTier = DifficultyTier.HARD;
        map.jump(1, 3).strafeTier = DifficultyTier.HARD;
        JumpStats peer = map.jump(1, 3);
        peer.attempts = 20;
        peer.successes = 0;

        double hardMediumPrior = StatsCalculator.priorSuccess(DifficultyClass.HARD_MEDIUM);
        double expectedCategoryMean = (12.0 * hardMediumPrior) / (12.0 + 20.0);
        CheckpointForecast changed = StatsCalculator.forecast(map, 1);
        JumpForecast target = changed.jumps().get(0);
        assertEquals(DifficultyClass.HARD_MEDIUM, target.difficultyClass());
        assertEquals(hardMediumPrior, target.priorSuccess(), 1.0e-12);
        assertEquals(expectedCategoryMean, target.categoryMean(), 1.0e-12);
        assertTrue(target.categoryMean() < fresh.jumps().get(0).categoryMean());

        // The untouched reference peer is still MEDIUM x MEDIUM and no longer
        // sees either adjusted jump in its pool.
        JumpForecast untouched = changed.jumps().get(7);
        assertEquals(DifficultyClass.MEDIUM_MEDIUM, untouched.difficultyClass());
        assertEquals(StatsCalculator.priorSuccess(DifficultyClass.MEDIUM_MEDIUM),
                untouched.categoryMean(), 1.0e-12);
    }
}
