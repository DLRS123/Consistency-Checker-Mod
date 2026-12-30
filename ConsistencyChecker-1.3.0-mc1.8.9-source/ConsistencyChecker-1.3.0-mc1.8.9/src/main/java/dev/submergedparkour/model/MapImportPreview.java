package dev.submergedparkour.model;

/**
 * Result of reading a workbook before touching saved state.  A preview with
 * {@link #existing()} true must be confirmed explicitly by the player before
 * it can overwrite the existing map.
 */
public final class MapImportPreview {
    private final CourseData course;
    private final boolean existing;

    MapImportPreview(CourseData course, boolean existing) {
        this.course = course;
        this.existing = existing;
    }

    public CourseData course() {
        return course;
    }

    public String mapName() {
        return course.map();
    }

    public int checkpointCount() {
        return course.checkpointCount();
    }

    public int jumpCount() {
        return course.jumpCount();
    }

    /** True when a map with this name already exists and needs Overwrite confirmation. */
    public boolean existing() {
        return existing;
    }
}
