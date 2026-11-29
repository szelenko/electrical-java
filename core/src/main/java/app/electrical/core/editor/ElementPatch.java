package app.electrical.core.editor;

import app.electrical.core.model.AtsState;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Phases;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * A partial edit of an element: only the present fields change. Which fields apply depends on the element kind
 * (a device: style, width, poles, label, marking, on, sides; an ATS: width, label, marking, sides, state, phases; an
 * accessory: width, label, marking, sides, phases); a field of another kind is rejected.
 */
public record ElementPatch(
        Optional<DeviceStyle> style,
        OptionalInt widthModules,
        OptionalInt poleCount,
        Optional<String> label,
        Optional<String> marking,
        Optional<Boolean> on,
        Optional<Boolean> sidesSwapped,
        Optional<AtsState> state,
        Optional<Phases> phases) {

    /** The patch that changes nothing. */
    public static ElementPatch none() {
        return new ElementPatch(Optional.empty(), OptionalInt.empty(), OptionalInt.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
    }

    public ElementPatch withStyle(DeviceStyle value) {
        return new ElementPatch(Optional.of(value), widthModules, poleCount, label, marking, on, sidesSwapped,
                state, phases);
    }

    public ElementPatch withWidth(int value) {
        return new ElementPatch(style, OptionalInt.of(value), poleCount, label, marking, on, sidesSwapped, state,
                phases);
    }

    public ElementPatch withPoleCount(int value) {
        return new ElementPatch(style, widthModules, OptionalInt.of(value), label, marking, on, sidesSwapped, state,
                phases);
    }

    public ElementPatch withLabel(String value) {
        return new ElementPatch(style, widthModules, poleCount, Optional.of(value), marking, on, sidesSwapped,
                state, phases);
    }

    public ElementPatch withMarking(String value) {
        return new ElementPatch(style, widthModules, poleCount, label, Optional.of(value), on, sidesSwapped, state,
                phases);
    }

    public ElementPatch withOn(boolean value) {
        return new ElementPatch(style, widthModules, poleCount, label, marking, Optional.of(value), sidesSwapped,
                state, phases);
    }

    public ElementPatch withSidesSwapped(boolean value) {
        return new ElementPatch(style, widthModules, poleCount, label, marking, on, Optional.of(value), state,
                phases);
    }

    public ElementPatch withState(AtsState value) {
        return new ElementPatch(style, widthModules, poleCount, label, marking, on, sidesSwapped,
                Optional.of(value), phases);
    }

    public ElementPatch withPhases(Phases value) {
        return new ElementPatch(style, widthModules, poleCount, label, marking, on, sidesSwapped, state,
                Optional.of(value));
    }
}
