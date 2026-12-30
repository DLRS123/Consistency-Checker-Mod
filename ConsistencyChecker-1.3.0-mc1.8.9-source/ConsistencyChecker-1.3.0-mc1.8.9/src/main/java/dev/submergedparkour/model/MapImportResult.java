package dev.submergedparkour.model;

public final class MapImportResult {
    private final String mapName;
    private final int checkpointCount;
    private final int jumpCount;
    private final boolean updatedExisting;

    public MapImportResult(
            String mapName, int checkpointCount, int jumpCount, boolean updatedExisting
    ) {
        this.mapName = mapName;
        this.checkpointCount = checkpointCount;
        this.jumpCount = jumpCount;
        this.updatedExisting = updatedExisting;
    }

    public String mapName() {
        return mapName;
    }

    public int checkpointCount() {
        return checkpointCount;
    }

    public int jumpCount() {
        return jumpCount;
    }

    public boolean updatedExisting() {
        return updatedExisting;
    }
}
