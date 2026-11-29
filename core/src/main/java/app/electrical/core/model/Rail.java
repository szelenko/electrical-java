package app.electrical.core.model;

import java.util.List;
import java.util.Objects;

/** A DIN rail: its centre-to-centre distance from the previous one (integer tenths of a millimetre), mounted items and busbars. */
public record Rail(
        String id,
        int spacingTenths,
        List<Element> elements,
        List<TerminalBlock> terminalBlocks,
        List<Busbar> busbars) {

    public Rail {
        Objects.requireNonNull(id);
        elements = List.copyOf(elements);
        terminalBlocks = List.copyOf(terminalBlocks);
        busbars = List.copyOf(busbars);
    }
}
