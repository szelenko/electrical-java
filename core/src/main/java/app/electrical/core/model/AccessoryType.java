package app.electrical.core.model;

import java.util.List;

/** Kind of accessory: surge protector, modular socket, indicator lamp. */
public enum AccessoryType implements Coded {
    SPD("spd"),
    SOCKET("socket"),
    LAMP("lamp");

    /** Role indexes: 0 = L / L1, 1 = L2, 2 = L3, 3 = N, 4 = PE. */
    public record Terminals(List<Integer> input, List<Integer> output) {
        public Terminals {
            input = List.copyOf(input);
            output = List.copyOf(output);
        }
    }

    private final String code;

    AccessoryType(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }

    /** Whether the type has a {@code phases} setting (surge protector and lamp). */
    public boolean hasPhases() {
        return this != SOCKET;
    }

    /** The terminals per side, as role indexes in drawing order (table in panel-domain, "Accessories"). */
    public Terminals terminals(AccessoryPhases phases) {
        List<Integer> lines = phases == AccessoryPhases.THREE ? List.of(0, 1, 2, 3) : List.of(0, 3);
        return switch (this) {
            case SPD -> new Terminals(lines, List.of(4));
            case SOCKET -> new Terminals(List.of(0, 3, 4), List.of());
            case LAMP -> new Terminals(lines, List.of());
        };
    }
}
