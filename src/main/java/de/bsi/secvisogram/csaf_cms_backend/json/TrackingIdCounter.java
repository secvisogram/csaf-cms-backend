package de.bsi.secvisogram.csaf_cms_backend.json;

/**
 * Names of the counters that number the tracking ids. Each name is the id of a row in the
 * {@code counters} table (see {@code CounterEntity}); the row holds the last number handed out.
 */
public final class TrackingIdCounter {

    /** Counter for the temporary tracking ids ({@code <company>-TEMP-<number>}). */
    public static final String TMP_OBJECT_ID = "TMP_TRACKING_ID_COUNTER";
    /** Counter for the final tracking ids ({@code <company>-<year>-<number>}). */
    public static final String FINAL_OBJECT_ID = "FINAL_TRACKING_ID_COUNTER";

    private TrackingIdCounter() {
        // constants only
    }
}
