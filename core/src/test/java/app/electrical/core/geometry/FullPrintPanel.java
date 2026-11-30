package app.electrical.core.geometry;

import static app.electrical.core.support.Panels.id;

import app.electrical.core.model.Accessory;
import app.electrical.core.model.AccessoryPhases;
import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.Ats;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.Bend;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.ContactSide;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.Device;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Element;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.OutputLoad;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Phases;
import app.electrical.core.model.Pole;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import app.electrical.core.support.Panels;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Java twin of the web test panel {@code frontend/src/editor/__tests__/fullPrintPanel.ts} that produced
 * {@code shared/fixtures/print-schematic.svg}: the same items with the same ids (by number). Only the four wires with
 * explicit bends are included (the others are automatic routes of the web editor, which this test source does not
 * recompute).
 */
final class FullPrintPanel {

    private FullPrintPanel() {
    }

    static final Captions UK = new Captions(n -> "Вх " + n, n -> "Вих " + n, "Верхній ряд клемників",
            "Нижній ряд клемників", "АВР", "А", "Б");

    private static List<CableWire> wires(WireColour colour, int... ids) {
        return IntStream.of(ids).mapToObj(n -> new CableWire(id(n), colour)).toList();
    }

    private static Device device(int n, int offset, int width, int poles, DeviceStyle style, boolean on,
                                 String label, String marking, boolean... transit) {
        List<Pole> list = transit.length > 0
                ? IntStream.range(0, transit.length).mapToObj(i -> new Pole(transit[i])).toList()
                : IntStream.range(0, poles).mapToObj(i -> new Pole(false)).toList();
        return new Device(id(n), offset, width, label, marking, false, style, on, list);
    }

    private static Device plain(int n, int offset, int width, int poles) {
        return device(n, offset, width, poles, DeviceStyle.BREAKER, true, "", "");
    }

    private static Ats ats(int n, int offset, int width, AtsState state, Phases phases) {
        return new Ats(id(n), offset, width, "", "", false, state, phases);
    }

    private static Accessory accessory(int n, int offset, int width, AccessoryType type, AccessoryPhases phases,
                                       String label, String marking, boolean swapped) {
        return new Accessory(id(n), offset, width, label, marking, swapped, type, phases);
    }

    static PanelContent content() {
        var rail1 = Panels.rail(10, List.<Element>of(
                device(20, 0, 1, 1, DeviceStyle.BREAKER, true, "QF", "Q1"),
                device(21, 1, 2, 2, DeviceStyle.RCD, false, "", ""),
                device(22, 3, 2, 2, DeviceStyle.VOLTAGE_RELAY, true, "", "", false, true),
                plain(23, 5, 2, 2),
                ats(24, 8, 3, AtsState.A, Phases.ONE),
                ats(25, 11, 3, AtsState.B, Phases.ONE),
                ats(26, 14, 3, AtsState.OFF, Phases.ONE)),
                List.of(Panels.block(40, 18, 1, 4), green(Panels.block(42, 20, 1, 3))),
                List.of(Panels.busbar(60, BusbarType.LN, 20, 2)));
        var rail2 = Panels.rail(11, List.<Element>of(
                device(70, 0, 2, 2, DeviceStyle.RCBO, true, "QFD", "D1"),
                device(71, 2, 2, 2, DeviceStyle.SWITCH, false, "", ""),
                device(72, 4, 1, 2, DeviceStyle.CONTACTOR, true, "KM1", ""),
                device(73, 5, 1, 1, DeviceStyle.IMPULSE_RELAY, false, "", ""),
                accessory(74, 6, 2, AccessoryType.SPD, AccessoryPhases.ONE, "FV1", "", false),
                accessory(75, 8, 4, AccessoryType.SPD, AccessoryPhases.THREE, "", "", false),
                accessory(76, 12, 3, AccessoryType.SOCKET, AccessoryPhases.NONE, "", "XS1", false),
                accessory(77, 15, 1, AccessoryType.LAMP, AccessoryPhases.ONE, "", "", false),
                accessory(78, 16, 1, AccessoryType.LAMP, AccessoryPhases.THREE, "HL", "", true)),
                List.of(), List.of(green(Panels.busbar(62, BusbarType.L, 70, 2))));
        var rail3 = Panels.rail(12, List.<Element>of(
                plain(100, 0, 1, 1), plain(101, 1, 1, 2), plain(102, 2, 1, 3), plain(103, 3, 1, 4),
                device(104, 5, 4, 4, DeviceStyle.VOLTAGE_RELAY, true, "", "", false, false, false, true),
                ats(105, 10, 4, AtsState.B, Phases.THREE)),
                List.of(), List.of(Panels.busbar(61, BusbarType.L3N, 100, 4)));
        return new PanelContent(40, CableSide.TOP, CableSide.BOTTOM,
                List.of(new InputCable(id(1), "", 2300, 5000, 400, List.of(
                                new CableWire(id(2), WireColour.BROWN), new CableWire(id(3), WireColour.BLUE))),
                        new InputCable(id(4), "", 2300, 5000, 400, wires(WireColour.GREEN_YELLOW, 5))),
                List.of(new OutputCable(id(6), "", "", OutputLoad.SOCKET, wires(WireColour.BLACK, 7)),
                        new OutputCable(id(8), "Світло", "", OutputLoad.LIGHTING, wires(WireColour.BLACK, 9))),
                List.of(Panels.block(50, 0, 2, 4), green(Panels.block(52, 4, 1, 2))), List.of(Panels.block(51, 2, 1, 2)),
                List.of(rail1, rail2, rail3), List.of(
                wire(33, WireColour.BROWN, Panels.feed(60, 0), Panels.tb(40, 1, ContactSide.LEFT), bend(-400, 300)),
                wire(34, WireColour.BROWN, Panels.tb(50, 0, ContactSide.TOP), Panels.tb(51, 0, ContactSide.BOTTOM)),
                wire(35, WireColour.GREEN_YELLOW, Panels.cableWire(7), Panels.tb(40, 2, ContactSide.LEFT),
                        bend(6000, -300), bend(6000, 4000)),
                wire(36, WireColour.BROWN, Panels.cableWire(9), Panels.tb(40, 3, ContactSide.LEFT),
                        bend(5000, 9000), bend(200, 9000))));
    }

    private static TerminalBlock green(TerminalBlock b) {
        return new TerminalBlock(b.id(), b.offsetModules(), b.widthModules(), b.terminalCount(),
                ItemColour.GREEN_YELLOW, b.label());
    }

    private static Busbar green(Busbar b) {
        return new Busbar(b.id(), b.type(), ItemColour.GREEN_YELLOW, b.firstElementId(), b.count());
    }

    private static Bend bend(int x, int y) {
        return new Bend(x, y);
    }

    private static Wire wire(int n, WireColour colour, Endpoint start, Endpoint end, Bend... bends) {
        return new Wire(id(n), colour, CrossSection.MM2_2_5, start, end, List.of(bends));
    }
}
