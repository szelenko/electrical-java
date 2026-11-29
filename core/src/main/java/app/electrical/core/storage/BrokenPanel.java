package app.electrical.core.storage;

import java.util.Objects;

/** A {@code *.json} file in the data directory that could not be loaded as a panel; listed, never fatal. */
public record BrokenPanel(String fileName, UnreadableReason reason, String detail) {

    public BrokenPanel {
        Objects.requireNonNull(fileName);
        Objects.requireNonNull(reason);
        Objects.requireNonNull(detail);
    }
}
