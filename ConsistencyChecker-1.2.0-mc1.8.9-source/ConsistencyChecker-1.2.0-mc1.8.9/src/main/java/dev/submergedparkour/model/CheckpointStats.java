package dev.submergedparkour.model;

import java.util.ArrayList;
import java.util.List;

public final class CheckpointStats {
    public int checkpoint;
    public List<JumpStats> jumps = new ArrayList<>();

    public CheckpointStats() {
    }

    public CheckpointStats(int checkpoint, int jumpCount) {
        this.checkpoint = checkpoint;
        for (int i = 0; i < jumpCount; i++) {
            this.jumps.add(new JumpStats());
        }
    }
}
