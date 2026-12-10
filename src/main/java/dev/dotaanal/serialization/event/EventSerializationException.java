package dev.dotaanal.serialization.event;

/** Raised when an event envelope or JSONL file violates the schema. */
public class EventSerializationException extends RuntimeException {

    public EventSerializationException(String message) {
        super(message);
    }

    public EventSerializationException(String message, Throwable cause) {
        super(message, cause);
    }
}
