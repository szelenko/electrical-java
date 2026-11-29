package app.electrical.core.model;

import java.util.List;
import java.util.Objects;

/** An ordinary device: on/off state, poles, a style. The pole index is the position in {@code poles}. */
public record Device(
        String id,
        int offsetModules,
        int widthModules,
        String label,
        String marking,
        boolean sidesSwapped,
        DeviceStyle style,
        boolean on,
        List<Pole> poles) implements Element {

    public Device {
        Objects.requireNonNull(id);
        Objects.requireNonNull(label);
        Objects.requireNonNull(marking);
        Objects.requireNonNull(style);
        poles = List.copyOf(poles);
    }

    public boolean hasCoil() {
        return style.hasCoil();
    }
}
