package app.electrical.core.model;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;

/** Timestamps (whole seconds, UTC) and trash state of a stored panel; part of the panel file. */
public record PanelMetadata(Instant createdAt, Instant updatedAt, TrashState trash) {

    public PanelMetadata {
        createdAt = Objects.requireNonNull(createdAt).truncatedTo(ChronoUnit.SECONDS);
        updatedAt = Objects.requireNonNull(updatedAt).truncatedTo(ChronoUnit.SECONDS);
        Objects.requireNonNull(trash);
    }

    /** Metadata of a panel created at {@code now}. */
    public static PanelMetadata created(Instant now) {
        return new PanelMetadata(now, now, new TrashState.Active());
    }

    public boolean isTrashed() {
        return trash instanceof TrashState.Trashed;
    }

    public Optional<Instant> trashedAt() {
        return trash instanceof TrashState.Trashed t ? Optional.of(t.at()) : Optional.empty();
    }

    public PanelMetadata updatedAt(Instant now) {
        return new PanelMetadata(createdAt, now, trash);
    }

    public PanelMetadata trashed(Instant now) {
        return new PanelMetadata(createdAt, updatedAt, new TrashState.Trashed(now));
    }

    public PanelMetadata restored() {
        return new PanelMetadata(createdAt, updatedAt, new TrashState.Active());
    }
}
