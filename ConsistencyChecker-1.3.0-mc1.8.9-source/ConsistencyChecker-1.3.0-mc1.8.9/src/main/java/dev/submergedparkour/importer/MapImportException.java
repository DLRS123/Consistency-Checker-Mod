package dev.submergedparkour.importer;

/** A user-correctable import error; its message is shown in the stats panel. */
public final class MapImportException extends Exception {
    public MapImportException(String message) {
        super(message);
    }
}
