package dev.submergedparkour.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public final class CheckpointDefinition {
    private int number;
    private List<JumpDefinition> jumps;

    /** For Gson. */
    @SuppressWarnings("unused")
    private CheckpointDefinition() {
    }

    public CheckpointDefinition(int number, List<JumpDefinition> jumps) {
        this.number = number;
        this.jumps = Collections.unmodifiableList(new ArrayList<JumpDefinition>(
                Objects.requireNonNull(jumps, "jumps")
        ));
    }

    public int number() {
        return number;
    }

    public List<JumpDefinition> jumps() {
        return jumps;
    }

    public int jumpCount() {
        return jumps.size();
    }
}
