package app.electrical.core.model;

import java.util.Objects;

/**
 * A surge protector, socket or lamp; its terminals conduct nothing. {@code phases} is {@link AccessoryPhases#ONE}
 * or {@link AccessoryPhases#THREE} for a surge protector and a lamp and {@link AccessoryPhases#NONE} for a socket.
 */
public record Accessory(
        String id,
        int offsetModules,
        int widthModules,
        String label,
        String marking,
        boolean sidesSwapped,
        AccessoryType type,
        AccessoryPhases phases) implements Element {

    public Accessory {
        Objects.requireNonNull(id);
        Objects.requireNonNull(label);
        Objects.requireNonNull(marking);
        Objects.requireNonNull(type);
        Objects.requireNonNull(phases);
    }
}
