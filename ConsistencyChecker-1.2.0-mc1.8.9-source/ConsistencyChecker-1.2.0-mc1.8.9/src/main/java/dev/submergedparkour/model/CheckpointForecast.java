package dev.submergedparkour.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class CheckpointForecast {
    private final int checkpoint;
    private final List<JumpForecast> jumps;
    private final double nextClearProbability;

    public CheckpointForecast(int checkpoint, List<JumpForecast> jumps, double nextClearProbability) {
        this.checkpoint = checkpoint;
        this.jumps = Collections.unmodifiableList(new ArrayList<JumpForecast>(jumps));
        this.nextClearProbability = nextClearProbability;
    }

    public int checkpoint() {
        return checkpoint;
    }

    public List<JumpForecast> jumps() {
        return jumps;
    }

    public double nextClearProbability() {
        return nextClearProbability;
    }
}
