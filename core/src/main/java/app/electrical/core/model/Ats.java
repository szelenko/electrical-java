package app.electrical.core.model;

import java.util.List;
import java.util.Objects;

/**
 * An automatic transfer switch. One phase: 4 inputs and 2 outputs; three phases: 8 and 4, addressed by stable
 * role indexes.
 */
public record Ats(
        String id,
        int offsetModules,
        int widthModules,
        String label,
        String marking,
        boolean sidesSwapped,
        AtsState state,
        Phases phases) implements Element {

    /** Input role indexes of source A / B per output {@code i} (cut to the output count). */
    public static final List<Integer> SOURCE_A = List.of(0, 1, 4, 5);
    public static final List<Integer> SOURCE_B = List.of(2, 3, 6, 7);

    public Ats {
        Objects.requireNonNull(id);
        Objects.requireNonNull(label);
        Objects.requireNonNull(marking);
        Objects.requireNonNull(state);
        Objects.requireNonNull(phases);
    }

    /** Number of inputs for {@code phases}: 8 for 3 phases, otherwise 4. */
    public static int inputCount(Phases phases) {
        return phases == Phases.THREE ? Limits.ATS_INPUTS_3P : Limits.ATS_INPUTS;
    }

    /** Number of outputs for {@code phases}: 4 for 3 phases, otherwise 2. */
    public static int outputCount(Phases phases) {
        return phases == Phases.THREE ? Limits.ATS_OUTPUTS_3P : Limits.ATS_OUTPUTS;
    }
}
