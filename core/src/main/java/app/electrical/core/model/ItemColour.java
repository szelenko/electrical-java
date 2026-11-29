package app.electrical.core.model;

import java.util.Optional;

/**
 * Colour of a terminal block or a busbar: the grey default look ({@link #DEFAULT}) or one of the wire
 * colours. {@code DEFAULT} is distinct from the explicit wire colour {@link WireColour#GREY}.
 */
public enum ItemColour {
    DEFAULT(null),
    BLACK(WireColour.BLACK),
    BROWN(WireColour.BROWN),
    RED(WireColour.RED),
    BLUE(WireColour.BLUE),
    GREY(WireColour.GREY),
    GREEN_YELLOW(WireColour.GREEN_YELLOW);

    private final WireColour wireColour;

    ItemColour(WireColour wireColour) {
        this.wireColour = wireColour;
    }

    /** The wire colour, empty for {@link #DEFAULT}. */
    public Optional<WireColour> wireColour() {
        return Optional.ofNullable(wireColour);
    }

    public static ItemColour of(WireColour colour) {
        for (ItemColour value : values()) {
            if (value.wireColour == colour) {
                return value;
            }
        }
        throw new IllegalArgumentException(colour.name());
    }
}
