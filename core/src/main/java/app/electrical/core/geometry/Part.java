package app.electrical.core.geometry;

import java.util.List;

/**
 * One drawn thing (a rail, an element, a wire ...) as an ordered list of primitives.
 *
 * @param id id of the model item it stands for (empty for the sheet)
 */
public record Part(Kind kind, String id, List<Primitive> primitives) {

    /** What a part draws. */
    public enum Kind {
        SHEET, RAIL, ROW_BAND, WIRE, CABLE_BOX, ROW_BLOCK, RAIL_BLOCK, ELEMENT, BUSBAR,
        CABLE_CONTACTS, BLOCK_CONTACTS, ELEMENT_CONTACTS, BUSBAR_FEEDS
    }

    public Part {
        primitives = List.copyOf(primitives);
    }
}
