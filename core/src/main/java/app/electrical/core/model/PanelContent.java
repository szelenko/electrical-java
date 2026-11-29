package app.electrical.core.model;

import java.util.List;
import java.util.Objects;

/** The stored content of a panel (everything except the name); derived drawing geometry is not stored. */
public record PanelContent(
        int railWidthModules,
        CableSide inputCableSide,
        CableSide outputCableSide,
        List<InputCable> inputCables,
        List<OutputCable> outputCables,
        List<TerminalBlock> terminalRow,
        List<TerminalBlock> bottomTerminalRow,
        List<Rail> rails,
        List<Wire> wires) {

    public PanelContent {
        Objects.requireNonNull(inputCableSide);
        Objects.requireNonNull(outputCableSide);
        inputCables = List.copyOf(inputCables);
        outputCables = List.copyOf(outputCables);
        terminalRow = List.copyOf(terminalRow);
        bottomTerminalRow = List.copyOf(bottomTerminalRow);
        rails = List.copyOf(rails);
        wires = List.copyOf(wires);
    }

    /** The blocks of a terminal row. */
    public List<TerminalBlock> row(Row row) {
        return row == Row.TOP ? terminalRow : bottomTerminalRow;
    }
}
