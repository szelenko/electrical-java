package app.electrical.core.support;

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
import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Phases;
import app.electrical.core.model.Pole;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Rail;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/** Small builders for model values used across the tests. */
public final class Panels {

    /** Source (input cable wire) ids {@code src(1)} .. {@code src(4)} belong to the input cable of {@link #base()}. */
    public static String src(int n) {
        return id(n);
    }

    /** A valid lowercase UUID with the number in its last group. */
    public static String id(int n) {
        return String.format("00000000-0000-4000-8000-%012d", n);
    }

    /** A valid panel id that no content id of these helpers collides with. */
    public static final String PANEL_ID = "11111111-1111-4111-8111-111111111111";

    private Panels() {
    }

    /** A panel with the valid test id. */
    public static Panel panel(String name, PanelContent content) {
        return new Panel(PANEL_ID, name, content);
    }

    /** A valid content: one input cable with four wires ({@code src(1..4)}), nothing else. */
    public static PanelContent base() {
        return new PanelContent(60, CableSide.TOP, CableSide.BOTTOM,
                List.of(inputCable(900, 4)), List.of(), List.of(), List.of(), List.of(), List.of());
    }

    public static InputCable inputCable(int cableId, int wires) {
        return new InputCable(id(cableId), "", 2300, 5000, 400,
                IntStream.rangeClosed(1, wires).mapToObj(i -> new CableWire(src(i), WireColour.BROWN)).toList());
    }

    public static OutputCable outputCable(int cableId, int firstWireId, int wires) {
        return new OutputCable(id(cableId), "", "", app.electrical.core.model.OutputLoad.SOCKET,
                IntStream.range(0, wires).mapToObj(i -> new CableWire(id(firstWireId + i), WireColour.BLUE)).toList());
    }

    // ---- content modifiers ----

    public static PanelContent withRails(PanelContent c, Rail... rails) {
        return new PanelContent(c.railWidthModules(), c.inputCableSide(), c.outputCableSide(),
                c.inputCables(), c.outputCables(), c.terminalRow(), c.bottomTerminalRow(), List.of(rails),
                c.wires());
    }

    public static PanelContent withWires(PanelContent c, List<Wire> wires) {
        return new PanelContent(c.railWidthModules(), c.inputCableSide(), c.outputCableSide(),
                c.inputCables(), c.outputCables(), c.terminalRow(), c.bottomTerminalRow(), c.rails(), wires);
    }

    public static PanelContent withWires(PanelContent c, Wire... wires) {
        return withWires(c, List.of(wires));
    }

    public static PanelContent withRows(PanelContent c, List<TerminalBlock> top, List<TerminalBlock> bottom) {
        return new PanelContent(c.railWidthModules(), c.inputCableSide(), c.outputCableSide(),
                c.inputCables(), c.outputCables(), top, bottom, c.rails(), c.wires());
    }

    public static PanelContent withCables(PanelContent c, List<InputCable> in, List<OutputCable> out) {
        return new PanelContent(c.railWidthModules(), c.inputCableSide(), c.outputCableSide(),
                in, out, c.terminalRow(), c.bottomTerminalRow(), c.rails(), c.wires());
    }

    public static PanelContent withRailWidth(PanelContent c, int railWidth) {
        return new PanelContent(railWidth, c.inputCableSide(), c.outputCableSide(),
                c.inputCables(), c.outputCables(), c.terminalRow(), c.bottomTerminalRow(), c.rails(), c.wires());
    }

    // ---- items ----

    public static Rail rail(int railId, List<Element> elements, List<TerminalBlock> blocks, List<Busbar> busbars) {
        return new Rail(id(5000 + railId), 1500, elements, blocks, busbars);
    }

    public static Rail rail(int railId, Element... elements) {
        return rail(railId, List.of(elements), List.of(), List.of());
    }

    public static Rail rail(int railId, List<Element> elements, List<Busbar> busbars) {
        return rail(railId, elements, List.of(), busbars);
    }

    /** A device with {@code poles} non-transit poles, on. */
    public static Device breaker(int elementId, int offset, int width, int poles) {
        return device(elementId, offset, width, DeviceStyle.BREAKER, true, poles);
    }

    public static Device device(int elementId, int offset, int width, DeviceStyle style, boolean on, int poles) {
        return new Device(id(elementId), offset, width, "", "", false, style, on,
                IntStream.range(0, poles).mapToObj(i -> new Pole(false)).toList());
    }

    /** A device whose poles' transit flags are given. */
    public static Device device(int elementId, int offset, int width, boolean on, boolean... transit) {
        List<Pole> poles = new ArrayList<>();
        for (boolean t : transit) {
            poles.add(new Pole(t));
        }
        return new Device(id(elementId), offset, width, "", "", false, DeviceStyle.BREAKER, on, poles);
    }

    public static Device swapped(Device d) {
        return new Device(d.id(), d.offsetModules(), d.widthModules(), d.label(), d.marking(), true, d.style(),
                d.on(), d.poles());
    }

    public static Device labelled(Device d, String label, String marking) {
        return new Device(d.id(), d.offsetModules(), d.widthModules(), label, marking, d.sidesSwapped(), d.style(),
                d.on(), d.poles());
    }

    /** An ATS with 1 or 3 phases. */
    public static Ats ats(int elementId, int offset, int width, AtsState state, int phases) {
        return new Ats(id(elementId), offset, width, "", "", false, state, phases == 3 ? Phases.THREE : Phases.ONE);
    }

    /** An accessory; {@code phases} is 1 or 3, or 0 for none (a socket). */
    public static Accessory accessory(int elementId, int offset, int width, AccessoryType type, int phases) {
        AccessoryPhases accessoryPhases = switch (phases) {
            case 0 -> AccessoryPhases.NONE;
            case 1 -> AccessoryPhases.ONE;
            case 3 -> AccessoryPhases.THREE;
            default -> throw new IllegalArgumentException("phases " + phases);
        };
        return new Accessory(id(elementId), offset, width, "", "", false, type, accessoryPhases);
    }

    public static TerminalBlock block(int blockId, int offset, int width, int terminals) {
        return new TerminalBlock(id(blockId), offset, width, terminals, ItemColour.DEFAULT, "");
    }

    public static Busbar busbar(int busbarId, BusbarType type, int firstElementId, int count) {
        return new Busbar(id(busbarId), type, ItemColour.DEFAULT, id(firstElementId), count);
    }

    // ---- wires and endpoints ----

    public static Wire wire(int wireId, Endpoint start, Endpoint end) {
        return new Wire(id(wireId), WireColour.BROWN, CrossSection.MM2_2_5, start, end, List.of());
    }

    public static Wire wire(int wireId, Endpoint start, Endpoint end, List<Bend> bends) {
        return new Wire(id(wireId), WireColour.BROWN, CrossSection.MM2_2_5, start, end, bends);
    }

    public static Endpoint source(int n) {
        return new Endpoint.CableWireRef(src(n));
    }

    public static Endpoint cableWire(int n) {
        return new Endpoint.CableWireRef(id(n));
    }

    public static Endpoint in(int elementId, int index) {
        return new Endpoint.PoleTerminal(id(elementId), index, PoleSide.INPUT);
    }

    public static Endpoint out(int elementId, int index) {
        return new Endpoint.PoleTerminal(id(elementId), index, PoleSide.OUTPUT);
    }

    public static Endpoint coil(int elementId, int index) {
        return new Endpoint.PoleTerminal(id(elementId), index, PoleSide.COIL);
    }

    public static Endpoint tb(int blockId, int index, ContactSide side) {
        return new Endpoint.BlockTerminal(id(blockId), index, side);
    }

    public static Endpoint feed(int busbarId, int index) {
        return new Endpoint.BusbarFeed(id(busbarId), index);
    }
}
