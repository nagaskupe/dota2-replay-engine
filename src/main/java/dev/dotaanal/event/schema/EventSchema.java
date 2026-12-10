package dev.dotaanal.event.schema;

/** Version markers embedded in every serialized event envelope. */
public final class EventSchema {

    /** Increment only with a documented, backwards-incompatible envelope change. */
    public static final int SCHEMA_VERSION = 1;

    /** Version of the normalization logic that produced the event. */
    public static final String PARSER_VERSION = "0.2.0";

    private EventSchema() {
    }
}
