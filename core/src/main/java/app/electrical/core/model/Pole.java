package app.electrical.core.model;

/** One pole of a device (one input and one output terminal); a transit pole conducts when the device is off. */
public record Pole(boolean transit) {
}
