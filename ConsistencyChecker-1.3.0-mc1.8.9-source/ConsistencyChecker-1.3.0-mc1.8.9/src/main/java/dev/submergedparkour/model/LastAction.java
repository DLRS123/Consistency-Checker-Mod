package dev.submergedparkour.model;

/**
 * The single undoable action.  jumpIndex is zero-based and meaningful only
 * for DEATH; checkpoint is one-based.
 */
public final class LastAction {
    public enum Type {
        DEATH,
        CLEAR
    }

    public Type type;
    public int checkpoint;
    public int jumpIndex = -1;

    public LastAction() {
    }

    public LastAction(Type type, int checkpoint, int jumpIndex) {
        this.type = type;
        this.checkpoint = checkpoint;
        this.jumpIndex = jumpIndex;
    }
}
