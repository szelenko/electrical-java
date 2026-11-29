package app.electrical.core.editor;

import java.util.Objects;

/** A reference to something selectable in the editor. */
public record ItemRef(Kind kind, String id) {

    /** What the reference points at. */
    public enum Kind {
        RAIL, ELEMENT, BLOCK, BUSBAR, INPUT_CABLE, OUTPUT_CABLE, CABLE_WIRE, WIRE
    }

    public ItemRef {
        Objects.requireNonNull(kind);
        Objects.requireNonNull(id);
    }
}
