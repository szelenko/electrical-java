package app.electrical.core.model;

import java.util.Objects;

/** A terminal block: a bar of electrically joined contacts, on a rail or in a terminal row. */
public record TerminalBlock(
        String id,
        int offsetModules,
        int widthModules,
        int terminalCount,
        ItemColour colour,
        String label) implements RailItem {

    public TerminalBlock {
        Objects.requireNonNull(id);
        Objects.requireNonNull(colour);
        Objects.requireNonNull(label);
    }
}
