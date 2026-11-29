package app.electrical.core.model;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/** Whether a stored panel is in use or in the trash (and since when). */
public sealed interface TrashState {

    /** The panel is in use. */
    record Active() implements TrashState {
    }

    /** The panel was moved to the trash at {@code at} (whole-second precision). */
    record Trashed(Instant at) implements TrashState {
        public Trashed {
            at = Objects.requireNonNull(at).truncatedTo(ChronoUnit.SECONDS);
        }
    }
}
