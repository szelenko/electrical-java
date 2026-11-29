package app.electrical.core.model;

import java.util.Optional;

/** Number of phases of an ATS or of a surge protector / lamp: single-phase or three-phase. */
public enum Phases {
    ONE(1),
    THREE(3);

    private final int count;

    Phases(int count) {
        this.count = count;
    }

    /** The number as stored in the file: 1 or 3. */
    public int count() {
        return count;
    }

    /** The phases for a stored number; empty for anything but 1 or 3. */
    public static Optional<Phases> of(int count) {
        for (Phases phases : values()) {
            if (phases.count == count) {
                return Optional.of(phases);
            }
        }
        return Optional.empty();
    }
}
