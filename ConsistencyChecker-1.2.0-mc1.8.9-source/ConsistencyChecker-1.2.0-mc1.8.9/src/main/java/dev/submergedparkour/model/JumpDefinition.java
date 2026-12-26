package dev.submergedparkour.model;

import java.util.Objects;

/** One imported jump.  Raw G/H text is retained for auditability. */
public final class JumpDefinition {
    private int index;
    private String name;
    private DifficultyTier strafeTier;
    private DifficultyTier turnTier;
    private String strafeRaw;
    private String turnRaw;
    private int sourceRow;

    /** For Gson. */
    @SuppressWarnings("unused")
    private JumpDefinition() {
    }

    public JumpDefinition(
            int index,
            String name,
            DifficultyTier strafeTier,
            DifficultyTier turnTier,
            String strafeRaw,
            String turnRaw,
            int sourceRow
    ) {
        this.index = index;
        this.name = Objects.requireNonNull(name, "name");
        this.strafeTier = Objects.requireNonNull(strafeTier, "strafeTier");
        this.turnTier = Objects.requireNonNull(turnTier, "turnTier");
        this.strafeRaw = strafeRaw == null ? "" : strafeRaw;
        this.turnRaw = turnRaw == null ? "" : turnRaw;
        this.sourceRow = sourceRow;
    }

    public int index() {
        return index;
    }

    public String name() {
        return name;
    }

    public DifficultyTier strafeTier() {
        return strafeTier;
    }

    public DifficultyTier turnTier() {
        return turnTier;
    }

    public String strafeRaw() {
        return strafeRaw;
    }

    public String turnRaw() {
        return turnRaw;
    }

    public int sourceRow() {
        return sourceRow;
    }

    public DifficultyClass difficultyClass() {
        return DifficultyClass.of(strafeTier, turnTier);
    }
}
