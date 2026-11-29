package app.electrical.core.editor;

import java.util.Optional;
import java.util.OptionalInt;

/** A partial edit of an input cable; the rating is in fixed-scale integers (tenths of a volt, hundredths). */
public record InputCablePatch(
        Optional<String> label,
        OptionalInt voltageTenths,
        OptionalInt frequencyHundredths,
        OptionalInt crossSectionHundredths) {

    public static InputCablePatch none() {
        return new InputCablePatch(Optional.empty(), OptionalInt.empty(), OptionalInt.empty(), OptionalInt.empty());
    }

    public InputCablePatch withLabel(String value) {
        return new InputCablePatch(Optional.of(value), voltageTenths, frequencyHundredths, crossSectionHundredths);
    }

    public InputCablePatch withVoltageTenths(int value) {
        return new InputCablePatch(label, OptionalInt.of(value), frequencyHundredths, crossSectionHundredths);
    }

    public InputCablePatch withFrequencyHundredths(int value) {
        return new InputCablePatch(label, voltageTenths, OptionalInt.of(value), crossSectionHundredths);
    }

    public InputCablePatch withCrossSectionHundredths(int value) {
        return new InputCablePatch(label, voltageTenths, frequencyHundredths, OptionalInt.of(value));
    }
}
