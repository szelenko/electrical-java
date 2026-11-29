package app.electrical.core.model;

import java.util.Objects;

/** A panel together with the metadata kept in its file. */
public record StoredPanel(Panel panel, PanelMetadata metadata) {

    public StoredPanel {
        Objects.requireNonNull(panel);
        Objects.requireNonNull(metadata);
    }

    public String id() {
        return panel.id();
    }

    public String name() {
        return panel.name();
    }

    public boolean isTrashed() {
        return metadata.isTrashed();
    }
}
