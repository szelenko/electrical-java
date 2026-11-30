package app.electrical.app.update;

import java.time.Duration;
import java.time.Instant;

/** When the silent check at startup is due. */
public final class CheckSchedule {

    static final Duration INTERVAL = Duration.ofHours(24);

    private CheckSchedule() {
    }

    /**
     * @param enabled         the {@code updates.autoCheck} setting
     * @param lastCheckEpoch  the last check, epoch seconds (0 = never)
     */
    public static boolean isDue(boolean enabled, long lastCheckEpoch, Instant now) {
        if (!enabled) {
            return false;
        }
        Instant last = Instant.ofEpochSecond(lastCheckEpoch);
        // a last check in the future (the clock was changed) counts as due
        return last.isAfter(now) || !now.isBefore(last.plus(INTERVAL));
    }
}
