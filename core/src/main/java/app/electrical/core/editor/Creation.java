package app.electrical.core.editor;

import app.electrical.core.model.Accessory;
import app.electrical.core.model.AccessoryPhases;
import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.Ats;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.Device;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.Limits;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.OutputLoad;
import app.electrical.core.model.Phases;
import app.electrical.core.model.Pole;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.WireColour;
import java.util.ArrayList;
import java.util.List;

/**
 * Creation defaults of everything the add-element dialog creates, in the 1-phase and 3-phase mode (the mode is a
 * {@link Phases}: {@code ONE} or {@code THREE}). Defaults apply only when the item is created.
 */
public final class Creation {

    /** Width and transit flag per pole of a new device. */
    public record DeviceDefaults(int widthModules, List<Boolean> transit) {
        public DeviceDefaults {
            transit = List.copyOf(transit);
        }
    }

    /** A new terminal block has 2 contacts and 1 module, on a rail and in a row alike. */
    public static final int NEW_BLOCK_TERMINALS = 2;
    public static final int NEW_BLOCK_WIDTH = 1;

    private Creation() {
    }

    /** Width and transit flags of a new device of {@code style} in the given mode. */
    public static DeviceDefaults deviceDefaults(DeviceStyle style, Phases mode) {
        if (mode == Phases.THREE) {
            switch (style) {
                case BREAKER -> {
                    return new DeviceDefaults(3, List.of(false, false, false));
                }
                case RCD, RCBO, SWITCH -> {
                    return new DeviceDefaults(4, List.of(false, false, false, false));
                }
                case VOLTAGE_RELAY -> {
                    return new DeviceDefaults(4, List.of(false, false, false, true));
                }
                // a contactor's 4 poles fit 2 modules with the coil (poles + 1 <= 4 x width)
                case CONTACTOR -> {
                    return new DeviceDefaults(2, List.of(false, false, false, false));
                }
                case IMPULSE_RELAY -> {
                    // the same in both modes
                }
            }
        }
        return switch (style) {
            case BREAKER -> new DeviceDefaults(1, List.of(false));
            case RCD, RCBO, SWITCH -> new DeviceDefaults(2, List.of(false, false));
            // the second pole (neutral) passes through
            case VOLTAGE_RELAY -> new DeviceDefaults(2, List.of(false, true));
            case CONTACTOR -> new DeviceDefaults(1, List.of(false, false));
            case IMPULSE_RELAY -> new DeviceDefaults(1, List.of(false));
        };
    }

    /** A new device of {@code style} with its creation defaults, switched on. */
    public static Device newDevice(DeviceStyle style, String id, int offsetModules, Phases mode) {
        DeviceDefaults d = deviceDefaults(style, mode);
        List<Pole> poles = new ArrayList<>();
        d.transit().forEach(t -> poles.add(new Pole(t)));
        return new Device(id, offsetModules, d.widthModules(), "", "", false, style, true, poles);
    }

    /** Default width of a new ATS: 2 (1 phase) / 4 (3 phases). */
    public static int atsDefaultWidth(Phases phases) {
        return phases == Phases.THREE ? 4 : 2;
    }

    /** A new ATS in state A with its creation defaults. */
    public static Ats newAts(String id, int offsetModules, Phases phases) {
        return new Ats(id, offsetModules, atsDefaultWidth(phases), "", "", false, AtsState.A, phases);
    }

    /** The {@code phases} of a new accessory in the given mode: none for a socket. */
    public static AccessoryPhases accessoryPhases(AccessoryType type, Phases mode) {
        if (!type.hasPhases()) {
            return AccessoryPhases.NONE;
        }
        return mode == Phases.THREE ? AccessoryPhases.THREE : AccessoryPhases.ONE;
    }

    /** Default width: surge protector 2 (1 phase) / 4 (3 phases), socket 3, lamp 1. */
    public static int accessoryDefaultWidth(AccessoryType type, AccessoryPhases phases) {
        return switch (type) {
            case SPD -> phases == AccessoryPhases.THREE ? 4 : 2;
            case SOCKET -> 3;
            case LAMP -> 1;
        };
    }

    /** A new accessory of {@code type} with its creation defaults. */
    public static Accessory newAccessory(AccessoryType type, String id, int offsetModules, Phases mode) {
        AccessoryPhases phases = accessoryPhases(type, mode);
        return new Accessory(id, offsetModules, accessoryDefaultWidth(type, phases), "", "", false, type, phases);
    }

    /** A new terminal block on a rail (1 module, 2 contacts, grey). */
    public static TerminalBlock newRailBlock(String id, int offsetModules) {
        return new TerminalBlock(id, offsetModules, NEW_BLOCK_WIDTH, NEW_BLOCK_TERMINALS, ItemColour.DEFAULT, "");
    }

    /** A new terminal block in a terminal row (1 module, 2 contacts, grey). */
    public static TerminalBlock newRowBlock(String id, int offsetModules) {
        return new TerminalBlock(id, offsetModules, Limits.rowBlockWidth(NEW_BLOCK_TERMINALS), NEW_BLOCK_TERMINALS,
                ItemColour.DEFAULT, "");
    }

    /** The busbar card of the dialog: {@code L} / {@code LN} in 1-phase mode, {@code L3} / {@code L3N} in 3-phase. */
    public static BusbarType busbarType(Phases mode, boolean withNeutral) {
        if (mode == Phases.THREE) {
            return withNeutral ? BusbarType.L3N : BusbarType.L3;
        }
        return withNeutral ? BusbarType.LN : BusbarType.L;
    }

    private static List<CableWire> defaultWires(String brownWireId, String blueWireId) {
        return List.of(new CableWire(brownWireId, WireColour.BROWN), new CableWire(blueWireId, WireColour.BLUE));
    }

    /** A new input cable: 230 V, 50 Hz, 4 mm2, two wires brown and blue, empty mark. */
    public static InputCable newInputCable(String id, String brownWireId, String blueWireId) {
        return new InputCable(id, "", Limits.DEFAULT_VOLTAGE_TENTHS, Limits.DEFAULT_FREQUENCY_HUNDREDTHS,
                Limits.DEFAULT_CABLE_CROSS_SECTION_HUNDREDTHS, defaultWires(brownWireId, blueWireId));
    }

    /** A new output cable: load {@code socket}, two wires brown and blue, empty mark and description. */
    public static OutputCable newOutputCable(String id, String brownWireId, String blueWireId) {
        return new OutputCable(id, "", "", OutputLoad.SOCKET, defaultWires(brownWireId, blueWireId));
    }
}
