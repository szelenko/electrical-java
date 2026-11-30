package app.electrical.core.editor;

import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.geometry.Layout;
import app.electrical.core.geometry.PanelLayout;
import app.electrical.core.geometry.Pt;
import app.electrical.core.geometry.Terminals;
import app.electrical.core.model.Accessory;
import app.electrical.core.model.AccessoryPhases;
import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.Ats;
import app.electrical.core.model.AtsState;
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
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Rail;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Builders for the editor command tests, a port of the web {@code domain/__tests__/helpers.ts}: numbered items with
 * UUID ids ({@code id(n)}), a small "world" panel with automatically routed wires, and command runners.
 */
final class EditorFixtures {

    private EditorFixtures() {
    }

    // ---- results ----

    static CommandResult.Applied ok(CommandResult result) {
        assertThat(result).isInstanceOf(CommandResult.Applied.class);
        return (CommandResult.Applied) result;
    }

    static PanelContent run(PanelContent content, Command command) {
        return ok(command.apply(content)).content();
    }

    static CommandResult.Applied runResult(PanelContent content, Command command) {
        return ok(command.apply(content));
    }

    static Rejection rejection(PanelContent content, Command command) {
        CommandResult result = command.apply(content);
        assertThat(result).as("expected a rejection").isInstanceOf(CommandResult.Rejected.class);
        return ((CommandResult.Rejected) result).reason();
    }

    static CommandResult.Rejected rejected(PanelContent content, Command command) {
        CommandResult result = command.apply(content);
        assertThat(result).as("expected a rejection").isInstanceOf(CommandResult.Rejected.class);
        return (CommandResult.Rejected) result;
    }

    // ---- points, endpoints ----

    static Pt p(int x, int y) {
        return new Pt(x, y);
    }

    static Endpoint cw(int wireId) {
        return new Endpoint.CableWireRef(id(wireId));
    }

    static Endpoint pole(int elementId, int index, PoleSide side) {
        return new Endpoint.PoleTerminal(id(elementId), index, side);
    }

    static Endpoint in(int elementId, int index) {
        return pole(elementId, index, PoleSide.INPUT);
    }

    static Endpoint out(int elementId, int index) {
        return pole(elementId, index, PoleSide.OUTPUT);
    }

    static Endpoint coil(int elementId, int index) {
        return pole(elementId, index, PoleSide.COIL);
    }

    static Endpoint term(int blockId, int index, ContactSide side) {
        return new Endpoint.BlockTerminal(id(blockId), index, side);
    }

    static Endpoint term(int blockId, int index) {
        return term(blockId, index, ContactSide.LEFT);
    }

    static Endpoint feed(int busbarId, int index) {
        return new Endpoint.BusbarFeed(id(busbarId), index);
    }

    // ---- items ----

    /** A breaker of {@code width} modules with {@code poles} non-transit poles, on. */
    static Device dev(int n, int offset, int width, int poles) {
        return device(n, offset, width, DeviceStyle.BREAKER, poles);
    }

    static Device device(int n, int offset, int width, DeviceStyle style, int poles) {
        return new Device(id(n), offset, width, "", "", false, style, true,
                IntStream.range(0, poles).mapToObj(i -> new Pole(false)).toList());
    }

    static Device swapped(Device d) {
        return new Device(d.id(), d.offsetModules(), d.widthModules(), d.label(), d.marking(), true, d.style(),
                d.on(), d.poles());
    }

    static Device labelled(Device d, String label, String marking) {
        return new Device(d.id(), d.offsetModules(), d.widthModules(), label, marking, d.sidesSwapped(), d.style(),
                d.on(), d.poles());
    }

    static Ats ats(int n, int offset, int width, int phases) {
        return new Ats(id(n), offset, width, "", "", false, AtsState.A, phases == 3 ? Phases.THREE : Phases.ONE);
    }

    static Accessory accessory(int n, int offset, AccessoryType type, int phases, int width) {
        AccessoryPhases p = switch (phases) {
            case 0 -> AccessoryPhases.NONE;
            case 1 -> AccessoryPhases.ONE;
            default -> AccessoryPhases.THREE;
        };
        return new Accessory(id(n), offset, width, "", "", false, type, p);
    }

    static TerminalBlock block(int n, int offset, int terminals) {
        return new TerminalBlock(id(n), offset, 1, terminals, ItemColour.DEFAULT, "");
    }

    /** A terminal-row block: width {@code ceil(terminals / 2)}. */
    static TerminalBlock rowBlock(int n, int offset, int terminals) {
        return new TerminalBlock(id(n), offset, (terminals + 1) / 2, terminals, ItemColour.DEFAULT, "");
    }

    static Busbar busbar(int n, BusbarType type, int firstElementId, int count) {
        return new Busbar(id(n), type, ItemColour.DEFAULT, id(firstElementId), count);
    }

    /** A rail with the given centre-to-centre spacing in millimetres. */
    static Rail rail(int n, int spacingMm, List<Element> elements, List<TerminalBlock> blocks, List<Busbar> busbars) {
        return new Rail(id(n), spacingMm * 10, elements, blocks, busbars);
    }

    static Rail rail(int n, int spacingMm, Element... elements) {
        return rail(n, spacingMm, List.of(elements), List.of(), List.of());
    }

    static Rail rail(int n, int spacingMm, List<Element> elements, List<Busbar> busbars) {
        return rail(n, spacingMm, elements, List.of(), busbars);
    }

    static InputCable inputCable(int n, int... wires) {
        return new InputCable(id(n), "", 2300, 5000, 400, cableWires(WireColour.BROWN, wires));
    }

    static OutputCable outputCable(int n, int... wires) {
        return new OutputCable(id(n), "", "", OutputLoad.SOCKET, cableWires(WireColour.BLACK, wires));
    }

    static List<CableWire> cableWires(WireColour colour, int... ids) {
        List<CableWire> out = new ArrayList<>();
        for (int w : ids) {
            out.add(new CableWire(id(w), colour));
        }
        return out;
    }

    static Wire wire(int n, Endpoint start, Endpoint end, Pt... bends) {
        return new Wire(id(n), WireColour.BROWN, CrossSection.MM2_2_5, start, end, Routes.toBends(List.of(bends)));
    }

    static WireCommands.NewWire newWire(int n, Endpoint start, Endpoint end, List<Pt> bends) {
        return new WireCommands.NewWire(id(n), start, end, WireColour.BROWN, CrossSection.MM2_2_5, bends);
    }

    // ---- contents ----

    /** Content with one input cable (id 1, wire 2), top/bottom sides, 24 modules. */
    static PanelContent content() {
        return new PanelContent(24, CableSide.TOP, CableSide.BOTTOM, List.of(inputCable(1, 2)), List.of(), List.of(),
                List.of(), List.of(), List.of());
    }

    static PanelContent content(int railWidth, List<InputCable> in, List<OutputCable> out, List<Rail> rails) {
        return new PanelContent(railWidth, CableSide.TOP, CableSide.BOTTOM, in, out, List.of(), List.of(), rails,
                List.of());
    }

    static PanelContent withRails(PanelContent c, Rail... rails) {
        return Edit.withRails(c, List.of(rails));
    }

    static PanelContent withWires(PanelContent c, List<Wire> wires) {
        return Edit.withWires(c, wires);
    }

    static PanelContent withRows(PanelContent c, List<TerminalBlock> top, List<TerminalBlock> bottom) {
        return new PanelContent(c.railWidthModules(), c.inputCableSide(), c.outputCableSide(), c.inputCables(),
                c.outputCables(), top, bottom, c.rails(), c.wires());
    }

    static PanelContent withSides(PanelContent c, CableSide input, CableSide output) {
        return Edit.withSides(c, input, output);
    }

    static PanelContent withWidth(PanelContent c, int width) {
        return Edit.withRailWidth(c, width);
    }

    // ---- routes ----

    static Layout layout(PanelContent c) {
        return PanelLayout.compute(c);
    }

    static Wire wireOf(PanelContent c, int n) {
        return c.wires().stream().filter(w -> w.id().equals(id(n))).findFirst().orElseThrow();
    }

    static List<Pt> bendsOf(PanelContent c, int n) {
        return Routes.bendPoints(wireOf(c, n));
    }

    static List<Pt> autoOf(PanelContent c, int n) {
        return Routes.autoRouteFor(layout(c), wireOf(c, n)).orElseThrow();
    }

    /** Ids of the wires whose drawn route (start, bends, end) has a diagonal segment. */
    static List<String> diagonalWires(PanelContent c) {
        Layout layout = layout(c);
        List<String> bad = new ArrayList<>();
        for (Wire w : c.wires()) {
            List<Pt> pts = new ArrayList<>();
            pts.add(Terminals.endpointPoint(layout, w.start()).orElseThrow());
            pts.addAll(Routes.bendPoints(w));
            pts.add(Terminals.endpointPoint(layout, w.end()).orElseThrow());
            for (int i = 0; i + 1 < pts.size(); i++) {
                if (pts.get(i).x() != pts.get(i + 1).x() && pts.get(i).y() != pts.get(i + 1).y()) {
                    bad.add(w.id());
                    break;
                }
            }
        }
        return bad;
    }

    /** A command adding a wire along the automatic route in the layout of the content it runs on. */
    static Command addAuto(int n, Endpoint start, Endpoint end) {
        return c -> {
            Wire probe = wire(n, start, end);
            List<Pt> bends = Routes.autoRouteFor(layout(c), probe).orElse(List.of());
            return WireCommands.addWire(newWire(n, start, end, bends)).apply(c);
        };
    }

    static PanelContent withAuto(PanelContent c, int n, Endpoint start, Endpoint end) {
        return run(c, addAuto(n, start, end));
    }

    /**
     * Port of the web {@code buildWorld()}:
     * C1 (id1: wires id2 brown, id3 blue), O1 (id4: wire id5); R1 id10 24 modules 150 mm: E1 id20 off 0 w2 2 poles,
     * E2 id21 off 4 w1 1 pole, B1 id40 off 8 w1 3 terminals; R2 id11 100 mm: B2 id41 off 0 w1 2 terminals;
     * wires (auto routed): W1 id30 cw2 -> E1.0 in; W2 id31 E1.1 out -> B1.2; W3 id32 B1.0 -> cw5; W4 id33 B2.1 -> E2.0 in.
     */
    static PanelContent world() {
        InputCable c1 = new InputCable(id(1), "", 2300, 5000, 400,
                List.of(new CableWire(id(2), WireColour.BROWN), new CableWire(id(3), WireColour.BLUE)));
        PanelContent c = new PanelContent(24, CableSide.TOP, CableSide.BOTTOM, List.of(c1),
                List.of(outputCable(4, 5)), List.of(), List.of(),
                List.of(rail(10, 150, List.of(dev(20, 0, 2, 2), dev(21, 4, 1, 1)), List.of(block(40, 8, 3)),
                        List.of()),
                        rail(11, 100, List.of(), List.of(block(41, 0, 2)), List.of())),
                List.of());
        c = withAuto(c, 30, cw(2), in(20, 0));
        c = withAuto(c, 31, out(20, 1), term(40, 2));
        c = withAuto(c, 32, term(40, 0), cw(5));
        c = withAuto(c, 33, term(41, 1), in(21, 0));
        return c;
    }

    static List<String> wireIds(PanelContent c) {
        return c.wires().stream().map(Wire::id).toList();
    }

    static List<String> ids(int... ns) {
        return IntStream.of(ns).mapToObj(app.electrical.core.support.Panels::id).toList();
    }

    static Element elementOf(PanelContent c, int n) {
        return c.rails().stream().flatMap(r -> r.elements().stream()).filter(e -> e.id().equals(id(n))).findFirst()
                .orElseThrow();
    }
}
