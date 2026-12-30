package dev.submergedparkour.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * One selectable map: its immutable course definition plus independent
 * player progress (counters, difficulty choices, current checkpoint, undo).
 */
public final class MapState {
    public String id;
    public String name;
    public String sourceSheet;
    public String sourceFileName;
    public boolean builtin;
    public int jumpCount;
    public int currentCheckpoint = 1;
    public LastAction lastAction;
    public List<CheckpointDefinition> course = new ArrayList<>();
    public List<CheckpointStats> checkpoints = new ArrayList<>();

    /** For Gson. */
    public MapState() {
    }

    public static MapState fresh(CourseData course, boolean builtin, String id) {
        MapState map = new MapState();
        map.id = id;
        map.name = course.map();
        map.sourceSheet = course.sourceSheet();
        map.sourceFileName = course.sourceWorkbook();
        map.builtin = builtin;
        map.jumpCount = course.jumpCount();
        map.course = new ArrayList<CheckpointDefinition>(course.checkpoints());
        map.currentCheckpoint = 1;
        map.normalize();
        return map;
    }

    public int checkpointCount() {
        return course.size();
    }

    public List<CheckpointDefinition> course() {
        return course;
    }

    public int jumpCount() {
        return jumpCount;
    }

    /** Returns a 1-based checkpoint definition. */
    public CheckpointDefinition checkpoint(int number) {
        if (number < 1 || number > course.size()) {
            throw new IllegalArgumentException("Checkpoint out of range: " + number);
        }
        CheckpointDefinition definition = course.get(number - 1);
        if (definition.number() != number) {
            throw new IllegalStateException("Checkpoint numbering is not contiguous at " + number);
        }
        return definition;
    }

    public CheckpointStats stats(int checkpointNumber) {
        return checkpoints.get(checkpointNumber - 1);
    }

    /** checkpointNumber is one-based; jumpIndex is zero-based. */
    public JumpStats jump(int checkpointNumber, int jumpIndex) {
        return checkpoints.get(checkpointNumber - 1).jumps.get(jumpIndex);
    }

    public boolean hasAnyRecord(int checkpointNumber) {
        return checkpoints.get(checkpointNumber - 1).jumps.stream()
                .anyMatch(stats -> !stats.isEmpty());
    }

    public boolean hasUsableCourse() {
        try {
            validateCourse();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Validates the course and aligns counters with it.  Missing counters,
     * missing difficulty fields from old versions and corrupt negative
     * values are repaired; an invalid undo token is dropped.
     */
    public void normalize() {
        validateCourse();
        currentCheckpoint = Math.max(1, Math.min(course.size(), currentCheckpoint));

        Map<Integer, CheckpointStats> loaded = new java.util.HashMap<Integer, CheckpointStats>();
        if (checkpoints != null) {
            for (CheckpointStats cp : checkpoints) {
                if (cp != null && cp.checkpoint >= 1) {
                    loaded.put(cp.checkpoint, cp);
                }
            }
        }

        List<CheckpointStats> aligned = new ArrayList<CheckpointStats>(course.size());
        int total = 0;
        for (CheckpointDefinition definition : course) {
            total += definition.jumpCount();
            CheckpointStats source = loaded.get(definition.number());
            CheckpointStats target = new CheckpointStats(
                    definition.number(), definition.jumpCount()
            );
            for (int i = 0; i < definition.jumpCount(); i++) {
                JumpStats dst = target.jumps.get(i);
                JumpStats src = source != null && source.jumps != null && i < source.jumps.size()
                        ? source.jumps.get(i) : null;
                JumpDefinition reference = definition.jumps().get(i);
                dst.strafeTier = src != null && src.strafeTier != null
                        ? src.strafeTier : reference.strafeTier();
                dst.turnTier = src != null && src.turnTier != null
                        ? src.turnTier : reference.turnTier();
                if (src != null) {
                    dst.attempts = Math.max(0L, src.attempts);
                    // A success is always an attempt too.  This also repairs old/corrupt files.
                    dst.successes = Math.max(0L, Math.min(src.successes, dst.attempts));
                }
            }
            aligned.add(target);
        }
        jumpCount = total;
        checkpoints = aligned;

        if (lastAction != null) {
            boolean valid = (lastAction.type == LastAction.Type.DEATH
                    || lastAction.type == LastAction.Type.CLEAR)
                    && lastAction.checkpoint >= 1
                    && lastAction.checkpoint <= course.size();
            if (valid && lastAction.type == LastAction.Type.DEATH) {
                valid = lastAction.jumpIndex >= 0
                        && lastAction.jumpIndex < checkpoint(lastAction.checkpoint).jumpCount();
            }
            if (!valid) {
                lastAction = null;
            }
        }
    }

    private void validateCourse() {
        if (course == null || course.isEmpty()) {
            throw new IllegalArgumentException("Map has no checkpoints");
        }
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Map has no name");
        }
        int total = 0;
        for (int i = 0; i < course.size(); i++) {
            CheckpointDefinition cp = course.get(i);
            if (cp == null || cp.number() != i + 1) {
                throw new IllegalArgumentException("Checkpoint numbering must be 1..N");
            }
            if (cp.jumps().isEmpty()) {
                throw new IllegalArgumentException("Checkpoint " + cp.number() + " has no jumps");
            }
            for (int j = 0; j < cp.jumps().size(); j++) {
                JumpDefinition jump = cp.jumps().get(j);
                if (jump.index() != j + 1) {
                    throw new IllegalArgumentException("Jump numbering is not contiguous");
                }
                if (jump.name() == null || jump.name().trim().isEmpty()) {
                    throw new IllegalArgumentException("Empty jump name");
                }
                if (jump.strafeTier() == null || jump.turnTier() == null) {
                    throw new IllegalArgumentException("Missing reference difficulty");
                }
            }
            total += cp.jumps().size();
        }
        // A stale count field is repaired by normalize after validation.
    }
}
