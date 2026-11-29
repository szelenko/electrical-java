package app.electrical.core.geometry;

import java.util.List;

/** Role indexes of the terminals on the input and output edge of an ATS or an accessory, in drawing order. */
public record TerminalRoles(List<Integer> input, List<Integer> output) {

    public TerminalRoles {
        input = List.copyOf(input);
        output = List.copyOf(output);
    }

    /** The ATS tables of panel-domain "ATS" (3-phase: A L1, A L2, A L3, A N, B L1, ...). */
    public static TerminalRoles ats(boolean threePhase) {
        return threePhase
                ? new TerminalRoles(List.of(0, 4, 5, 1, 2, 6, 7, 3), List.of(0, 2, 3, 1))
                : new TerminalRoles(List.of(0, 1, 2, 3), List.of(0, 1));
    }

    public List<Integer> side(boolean input) {
        return input ? this.input : this.output;
    }
}
