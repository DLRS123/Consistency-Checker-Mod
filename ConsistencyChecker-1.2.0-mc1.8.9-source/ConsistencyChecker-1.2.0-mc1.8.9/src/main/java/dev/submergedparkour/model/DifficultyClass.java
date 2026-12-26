package dev.submergedparkour.model;

/**
 * The sixteen combined classes (Strat column tier x Turn column tier).
 *
 * <p>The first component is the Strat (column G) tier, the second is the
 * Turn (column H) tier.  Both tiers can be changed by the player, so all
 * sixteen combinations are valid prediction classes.</p>
 */
public enum DifficultyClass {
    NO_NO(DifficultyTier.NO, DifficultyTier.NO),
    NO_EASY(DifficultyTier.NO, DifficultyTier.EASY),
    NO_MEDIUM(DifficultyTier.NO, DifficultyTier.MEDIUM),
    NO_HARD(DifficultyTier.NO, DifficultyTier.HARD),
    EASY_NO(DifficultyTier.EASY, DifficultyTier.NO),
    EASY_EASY(DifficultyTier.EASY, DifficultyTier.EASY),
    EASY_MEDIUM(DifficultyTier.EASY, DifficultyTier.MEDIUM),
    EASY_HARD(DifficultyTier.EASY, DifficultyTier.HARD),
    MEDIUM_NO(DifficultyTier.MEDIUM, DifficultyTier.NO),
    MEDIUM_EASY(DifficultyTier.MEDIUM, DifficultyTier.EASY),
    MEDIUM_MEDIUM(DifficultyTier.MEDIUM, DifficultyTier.MEDIUM),
    MEDIUM_HARD(DifficultyTier.MEDIUM, DifficultyTier.HARD),
    HARD_NO(DifficultyTier.HARD, DifficultyTier.NO),
    HARD_EASY(DifficultyTier.HARD, DifficultyTier.EASY),
    HARD_MEDIUM(DifficultyTier.HARD, DifficultyTier.MEDIUM),
    HARD_HARD(DifficultyTier.HARD, DifficultyTier.HARD);

    private final DifficultyTier strafe;
    private final DifficultyTier turn;

    DifficultyClass(DifficultyTier strafe, DifficultyTier turn) {
        this.strafe = strafe;
        this.turn = turn;
    }

    public DifficultyTier strafe() {
        return strafe;
    }

    public DifficultyTier turn() {
        return turn;
    }

    public static DifficultyClass of(DifficultyTier strafe, DifficultyTier turn) {
        return valueOf(strafe.name() + "_" + turn.name());
    }
}
