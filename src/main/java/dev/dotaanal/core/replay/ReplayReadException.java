package dev.dotaanal.core.replay;

/** Checked error for invalid or unreadable replay input. */
public class ReplayReadException extends Exception {

    public ReplayReadException(String message) {
        super(message);
    }

    public ReplayReadException(String message, Throwable cause) {
        super(message, cause);
    }
}
