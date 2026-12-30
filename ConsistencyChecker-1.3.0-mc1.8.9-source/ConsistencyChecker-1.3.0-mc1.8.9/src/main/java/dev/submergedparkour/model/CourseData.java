package dev.submergedparkour.model;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable campaign definition, loaded from the JSON bundled in the jar. */
public final class CourseData {
    public static final String RESOURCE = "/assets/submergedparkour/data/submerged.json";
    private static final Gson GSON = new Gson();
    private static volatile CourseData builtin;

    private final int schemaVersion;
    private final String map;
    private final String sourceWorkbook;
    private final String sourceSheet;
    private final int jumpCount;
    private final List<CheckpointDefinition> checkpoints;

    private CourseData(
            int schemaVersion,
            String map,
            String sourceWorkbook,
            String sourceSheet,
            int jumpCount,
            List<CheckpointDefinition> checkpoints
    ) {
        this.schemaVersion = schemaVersion;
        this.map = map;
        this.sourceWorkbook = sourceWorkbook;
        this.sourceSheet = sourceSheet;
        this.jumpCount = jumpCount;
        this.checkpoints = Collections.unmodifiableList(
                new ArrayList<CheckpointDefinition>(checkpoints)
        );
    }

    /** Builds a validated definition for a map parsed from an imported workbook. */
    public static CourseData of(
            String map,
            String sourceWorkbook,
            String sourceSheet,
            List<CheckpointDefinition> checkpoints
    ) {
        int total = 0;
        if (checkpoints != null) {
            for (CheckpointDefinition cp : checkpoints) {
                if (cp != null) {
                    total += cp.jumpCount();
                }
            }
        }
        CourseData course = new CourseData(
                2,
                map,
                sourceWorkbook == null ? "" : sourceWorkbook,
                sourceSheet == null ? "" : sourceSheet,
                total,
                checkpoints == null ? Collections.<CheckpointDefinition>emptyList() : checkpoints
        );
        course.validate();
        return course;
    }

    public int schemaVersion() {
        return schemaVersion;
    }

    public String map() {
        return map;
    }

    public String sourceWorkbook() {
        return sourceWorkbook;
    }

    public String sourceSheet() {
        return sourceSheet;
    }

    public int jumpCount() {
        return jumpCount;
    }

    public List<CheckpointDefinition> checkpoints() {
        return checkpoints;
    }

    public int checkpointCount() {
        return checkpoints.size();
    }

    /** Returns a 1-based checkpoint, or throws for an invalid number. */
    public CheckpointDefinition checkpoint(int number) {
        if (number < 1 || number > checkpoints.size()) {
            throw new IllegalArgumentException("Checkpoint out of range: " + number);
        }
        CheckpointDefinition definition = checkpoints.get(number - 1);
        if (definition.number() != number) {
            throw new IllegalStateException("Checkpoint numbering is not contiguous at " + number);
        }
        return definition;
    }

    public static CourseData builtin() {
        CourseData result = builtin;
        if (result == null) {
            synchronized (CourseData.class) {
                result = builtin;
                if (result == null) {
                    try {
                        result = loadResource();
                        builtin = result;
                    } catch (IOException | JsonParseException e) {
                        throw new IllegalStateException("Cannot load bundled Submerged data", e);
                    }
                }
            }
        }
        return result;
    }

    /** Public for parser tests; production uses {@link #builtin()}. */
    public static CourseData load(Reader reader) {
        RawCourse raw = GSON.fromJson(reader, RawCourse.class);
        if (raw == null) {
            throw new IllegalArgumentException("Course JSON is empty");
        }
        CourseData course = new CourseData(
                raw.schemaVersion,
                raw.map,
                raw.sourceWorkbook,
                raw.sourceSheet,
                raw.jumpCount,
                raw.checkpoints == null
                        ? Collections.<CheckpointDefinition>emptyList()
                        : raw.checkpoints
        );
        course.validate();
        return course;
    }

    private static CourseData loadResource() throws IOException {
        InputStream stream = CourseData.class.getResourceAsStream(RESOURCE);
        if (stream == null) {
            throw new IOException("Missing classpath resource: " + RESOURCE);
        }
        try (InputStream in = stream;
             Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return load(reader);
        }
    }

    private void validate() {
        if (schemaVersion != 2) {
            throw new IllegalArgumentException("Unsupported course schema: " + schemaVersion);
        }
        if (map == null || map.trim().isEmpty()) {
            throw new IllegalArgumentException("Map name is empty");
        }
        if (checkpoints == null || checkpoints.isEmpty()) {
            throw new IllegalArgumentException("Map must contain at least one checkpoint");
        }
        int total = 0;
        for (int i = 0; i < checkpoints.size(); i++) {
            CheckpointDefinition cp = checkpoints.get(i);
            if (cp.number() != i + 1) {
                throw new IllegalArgumentException("Checkpoint numbers must be contiguous from 1");
            }
            if (cp.jumps().isEmpty()) {
                throw new IllegalArgumentException("Checkpoint " + cp.number() + " has no jumps");
            }
            for (int j = 0; j < cp.jumps().size(); j++) {
                JumpDefinition jump = cp.jumps().get(j);
                if (jump.index() != j + 1) {
                    throw new IllegalArgumentException(
                            "Jump numbering is not contiguous in checkpoint " + cp.number()
                    );
                }
                if (jump.name() == null || jump.name().trim().isEmpty()) {
                    throw new IllegalArgumentException("Empty jump name");
                }
            }
            total += cp.jumps().size();
        }
        if (total != jumpCount) {
            throw new IllegalArgumentException(
                    "jumpCount=" + jumpCount + " but found " + total + " jumps"
            );
        }
    }

    private static final class RawCourse {
        int schemaVersion;
        String map;
        String sourceWorkbook;
        String sourceSheet;
        int jumpCount;
        List<CheckpointDefinition> checkpoints;
    }
}
