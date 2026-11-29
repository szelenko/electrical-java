package app.electrical.core.editor;

import app.electrical.core.model.ItemColour;
import java.util.Optional;
import java.util.OptionalInt;

/** A partial edit of a terminal block: only the present fields change. */
public record BlockPatch(OptionalInt terminalCount, Optional<ItemColour> colour, Optional<String> label) {

    public static BlockPatch none() {
        return new BlockPatch(OptionalInt.empty(), Optional.empty(), Optional.empty());
    }

    public BlockPatch withTerminalCount(int value) {
        return new BlockPatch(OptionalInt.of(value), colour, label);
    }

    public BlockPatch withColour(ItemColour value) {
        return new BlockPatch(terminalCount, Optional.of(value), label);
    }

    public BlockPatch withLabel(String value) {
        return new BlockPatch(terminalCount, colour, Optional.of(value));
    }
}
