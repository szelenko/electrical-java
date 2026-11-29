package app.electrical.core.model;

import java.util.Objects;

/**
 * A panel: its stable {@code id} (a UUID; the storage key), its name (unique within the local storage, never a
 * file name) and its content.
 */
public record Panel(String id, String name, PanelContent content) {

    public Panel {
        Objects.requireNonNull(id);
        Objects.requireNonNull(name);
        Objects.requireNonNull(content);
    }
}
