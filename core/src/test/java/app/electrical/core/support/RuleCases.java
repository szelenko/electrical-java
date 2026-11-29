package app.electrical.core.support;

import static app.electrical.core.support.Panels.accessory;
import static app.electrical.core.support.Panels.ats;
import static app.electrical.core.support.Panels.base;
import static app.electrical.core.support.Panels.block;
import static app.electrical.core.support.Panels.breaker;
import static app.electrical.core.support.Panels.busbar;
import static app.electrical.core.support.Panels.cableWire;
import static app.electrical.core.support.Panels.coil;
import static app.electrical.core.support.Panels.device;
import static app.electrical.core.support.Panels.feed;
import static app.electrical.core.support.Panels.id;
import static app.electrical.core.support.Panels.in;
import static app.electrical.core.support.Panels.labelled;
import static app.electrical.core.support.Panels.out;
import static app.electrical.core.support.Panels.rail;
import static app.electrical.core.support.Panels.source;
import static app.electrical.core.support.Panels.src;
import static app.electrical.core.support.Panels.swapped;
import static app.electrical.core.support.Panels.tb;
import static app.electrical.core.support.Panels.wire;
import static app.electrical.core.support.Panels.withCables;
import static app.electrical.core.support.Panels.withRailWidth;
import static app.electrical.core.support.Panels.withRails;
import static app.electrical.core.support.Panels.withRows;
import static app.electrical.core.support.Panels.withWires;

import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.Bend;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.ContactSide;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Element;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * The rule catalogue of the validator: for every rule an invalid panel with the exact violation it must produce
 * (the Error case) and valid panels at the boundary (the Success case). Shared by the validator tests and the
 * violation-code contract test.
 */
public final class RuleCases {

    /** An invalid panel and the violation expected from it; {@code exclusive}: no other violation is allowed. */
    public record Error(String name, Panel panel, String path, String code, Map<String, Object> params,
                        boolean exclusive) {
        @Override
        public String toString() {
            return name;
        }
    }

    /** A valid panel at the boundary of a rule. */
    public record Valid(String name, Panel panel) {
        @Override
        public String toString() {
            return name;
        }
    }

    private RuleCases() {
    }

    private static final Map<String, Object> NONE = Map.of();

    private static Error err(String name, PanelContent c, String path, String code, Map<String, Object> params) {
        return new Error(name, Panels.panel("Panel", c), path, code, params, true);
    }

    private static Error err(String name, PanelContent c, String path, String code) {
        return err(name, c, path, code, NONE);
    }

    private static Error errAmong(String name, PanelContent c, String path, String code, Map<String, Object> params) {
        return new Error(name, Panels.panel("Panel", c), path, code, params, false);
    }

    private static Error name(String name, String panelName, String code, Map<String, Object> params) {
        return new Error(name, Panels.panel(panelName, base()), "name", code, params, true);
    }

    private static Valid ok(String name, PanelContent c) {
        return new Valid(name, Panels.panel("Panel", c));
    }

    private static PanelContent rails(Rail... rails) {
        return withRails(base(), rails);
    }

    private static PanelContent elements(Element... elements) {
        return rails(rail(1, elements));
    }

    private static PanelContent wired(PanelContent c, Wire wire) {
        return withWires(c, wire);
    }

    private static List<Element> devices(int count) {
        return IntStream.range(0, count).<Element>mapToObj(i -> breaker(10 + i, i, 1, 1)).toList();
    }

    private static PanelContent busbarOver(List<Element> elements, app.electrical.core.model.Busbar... busbars) {
        return rails(rail(1, elements, List.of(busbars)));
    }

    private static InputCable cable(int voltageTenths, int frequencyHundredths, int crossSectionHundredths) {
        return new InputCable(id(900), "", voltageTenths, frequencyHundredths, crossSectionHundredths, Panels.inputCable(900, 1).wires());
    }

    private static PanelContent withCable(InputCable cable) {
        return withCables(base(), List.of(cable), List.of());
    }

    private static List<Bend> bends(int count) {
        return IntStream.range(0, count).mapToObj(i -> new Bend(i, i)).toList();
    }

    private static String repeat(String s, int n) {
        return s.repeat(n);
    }

    public static List<Error> errors() {
        List<Error> list = new ArrayList<>();
        list.addAll(contentAndCables());
        list.addAll(rowsAndRails());
        list.addAll(elementRules());
        list.addAll(busbarRules());
        list.addAll(endpointRules());
        list.addAll(wireRules());
        list.addAll(nameRules());
        return list;
    }

    private static List<Error> contentAndCables() {
        List<InputCable> twentyOne = IntStream.range(0, 21)
                .mapToObj(i -> new InputCable(id(1000 + i), "", 2300, 5000, 400,
                        List.of(new app.electrical.core.model.CableWire(id(2000 + i),
                                app.electrical.core.model.WireColour.BROWN))))
                .toList();
        List<OutputCable> hundredOne = IntStream.range(0, 101)
                .mapToObj(i -> Panels.outputCable(3000 + i, 4000 + i, 1)).toList();
        PanelContent longDescription = withCables(base(), base().inputCables(), List.of(new OutputCable(id(500), "",
                repeat("d", 256), app.electrical.core.model.OutputLoad.SOCKET, Panels.outputCable(500, 501, 1).wires())));
        PanelContent longOutputLabel = withCables(base(), base().inputCables(), List.of(new OutputCable(id(500),
                repeat("l", 17), "", app.electrical.core.model.OutputLoad.SOCKET,
                Panels.outputCable(500, 501, 1).wires())));
        return List.of(
                err("railWidthModules 0 is out of range", withRailWidth(base(), 0), "content.railWidthModules",
                        "value.out_of_range", Map.of("min", 1, "max", 60)),
                err("railWidthModules 61 is out of range", withRailWidth(base(), 61), "content.railWidthModules",
                        "value.out_of_range", Map.of("min", 1, "max", 60)),
                err("no input cable", withCables(base(), List.of(), List.of()), "content.inputCables",
                        "input_cables.required"),
                err("21 input cables", withCables(base(), twentyOne, List.of()), "content.inputCables",
                        "input_cables.too_many", Map.of("max", 20)),
                err("101 output cables", withCables(base(), base().inputCables(), hundredOne), "content.outputCables",
                        "output_cables.too_many", Map.of("max", 100)),
                err("input cable without wires", withCables(base(), List.of(Panels.inputCable(900, 0)), List.of()),
                        "content.inputCables[0].wires", "cable.wire_count", Map.of("min", 1, "max", 4)),
                err("input cable with 5 wires", withCables(base(), List.of(Panels.inputCable(900, 5)), List.of()),
                        "content.inputCables[0].wires", "cable.wire_count", Map.of("min", 1, "max", 4)),
                err("output cable without wires",
                        withCables(base(), base().inputCables(), List.of(Panels.outputCable(500, 501, 0))),
                        "content.outputCables[0].wires", "cable.wire_count", Map.of("min", 1, "max", 4)),
                err("input cable label of 17 characters", withCable(new InputCable(id(900), repeat("x", 17), 2300, 5000, 400,
                        Panels.inputCable(900, 1).wires())), "content.inputCables[0].label", "value.too_long",
                        Map.of("max", 16)),
                err("output cable label of 17 characters", longOutputLabel, "content.outputCables[0].label",
                        "value.too_long", Map.of("max", 16)),
                err("output cable description of 256 characters", longDescription,
                        "content.outputCables[0].description", "value.too_long", Map.of("max", 255)),
                err("voltage 0", withCable(cable(0, 5000, 400)), "content.inputCables[0].voltage",
                        "value.out_of_range_above_min", Map.of("min", 0.0, "max", 99999.9)),
                err("voltage above the maximum", withCable(cable(1_000_000, 5000, 400)), "content.inputCables[0].voltage",
                        "value.out_of_range_above_min", Map.of("min", 0.0, "max", 99999.9)),
                err("negative frequency", withCable(cable(2300, -1, 400)), "content.inputCables[0].frequency",
                        "value.out_of_range", Map.of("min", 0.0, "max", 999.99)),
                err("cable cross-section above the maximum", withCable(cable(2300, 5000, 100_000)),
                        "content.inputCables[0].crossSection", "value.out_of_range_above_min",
                        Map.of("min", 0.0, "max", 999.99)),
                err("9 rails", withRails(base(), IntStream.range(0, 9).mapToObj(i -> rail(100 + i)).toArray(Rail[]::new)),
                        "content.rails", "rails.too_many", Map.of("max", 8)),
                err("malformed input cable id", withCables(base(), List.of(new InputCable("not-a-uuid", "", 2300, 5000, 400,
                        Panels.inputCable(900, 1).wires())), List.of()), "content.inputCables[0].id", "id.invalid"),
                err("uppercase UUID is not an id", withCables(base(), List.of(new InputCable(
                        "0000000A-0000-4000-8000-000000000001", "", 2300, 5000, 400,
                        Panels.inputCable(900, 1).wires())), List.of()), "content.inputCables[0].id", "id.invalid"),
                err("output cable reuses the input cable id", withCables(base(), base().inputCables(),
                        List.of(Panels.outputCable(900, 501, 1))), "content.outputCables[0].id", "id.duplicate"),
                err("element reuses a cable wire id", elements(breaker(1, 0, 1, 1)), "content.rails[0].elements[0].id",
                        "id.duplicate"),
                err("two elements share an id", elements(breaker(10, 0, 1, 1), breaker(10, 1, 1, 1)),
                        "content.rails[0].elements[1].id", "id.duplicate"));
    }

    private static List<Error> rowsAndRails() {
        TerminalBlock row61 = block(700, 0, 31, 61);
        List<TerminalBlock> sixtyOne = IntStream.range(0, 61).mapToObj(i -> block(700 + i, i, 1, 1)).toList();
        Rail spacingTooBig = new Rail(id(5001), 1_000_000, List.of(), List.of(), List.of());
        Rail spacingNegative = new Rail(id(5001), -1, List.of(), List.of(), List.of());
        return List.of(
                err("bottom row block does not fit", withRows(base(), List.of(), List.of(block(700, 59, 2, 4))),
                        "content.bottomTerminalRow[0].offsetModules", "row.does_not_fit", Map.of("row", "bottom")),
                err("top row block does not fit", withRows(base(), List.of(block(700, 59, 2, 4)), List.of()),
                        "content.terminalRow[0].offsetModules", "row.does_not_fit", Map.of("row", "top")),
                err("top row blocks overlap",
                        withRows(base(), List.of(block(700, 0, 2, 4), block(701, 1, 1, 2)), List.of()),
                        "content.terminalRow[1].offsetModules", "row.overlap", Map.of("row", "top")),
                err("bottom row blocks overlap",
                        withRows(base(), List.of(), List.of(block(700, 0, 1, 2), block(701, 0, 1, 2))),
                        "content.bottomTerminalRow[1].offsetModules", "row.overlap", Map.of("row", "bottom")),
                err("row block width does not match the terminal count",
                        withRows(base(), List.of(block(700, 0, 2, 5)), List.of()),
                        "content.terminalRow[0].widthModules", "row.block_width_mismatch", Map.of("expected", 3)),
                err("row block with 61 terminals", withRows(base(), List.of(row61), List.of()),
                        "content.terminalRow[0].terminalCount", "value.out_of_range", Map.of("min", 1, "max", 60)),
                errAmong("61 blocks in a row", withRows(base(), sixtyOne, List.of()), "content.terminalRow",
                        "row.too_many_blocks", Map.of("max", 60, "row", "top")),
                err("row block id shared with the other row",
                        withRows(base(), List.of(block(700, 0, 1, 2)), List.of(block(700, 0, 1, 2))),
                        "content.bottomTerminalRow[0].id", "id.duplicate"),
                err("element does not fit the rail", elements(breaker(10, 59, 2, 1)),
                        "content.rails[0].elements[0].offsetModules", "rail.does_not_fit"),
                err("narrower rail width makes a placed element not fit",
                        withRailWidth(elements(breaker(10, 9, 2, 1)), 10),
                        "content.rails[0].elements[0].offsetModules", "rail.does_not_fit"),
                err("elements overlap", elements(breaker(10, 0, 2, 1), breaker(11, 1, 1, 1)),
                        "content.rails[0].elements[1].offsetModules", "rail.overlap"),
                err("rail block overlaps an element", rails(rail(1, List.of(breaker(10, 0, 2, 1)),
                        List.of(block(700, 1, 1, 2)), List.of())),
                        "content.rails[0].terminalBlocks[0].offsetModules", "rail.overlap"),
                err("rail block is 2 modules wide", rails(rail(1, List.of(), List.of(block(700, 0, 2, 2)), List.of())),
                        "content.rails[0].terminalBlocks[0].widthModules", "rail_block.width"),
                err("rail block with 13 terminals", rails(rail(1, List.of(), List.of(block(700, 0, 1, 13)), List.of())),
                        "content.rails[0].terminalBlocks[0].terminalCount", "value.out_of_range",
                        Map.of("min", 1, "max", 12)),
                err("negative element offset", elements(breaker(10, -1, 1, 1)),
                        "content.rails[0].elements[0].offsetModules", "value.negative"),
                err("element of width 0", elements(breaker(10, 0, 0, 1)),
                        "content.rails[0].elements[0].widthModules", "value.too_small", Map.of("min", 1)),
                err("rail spacing above 99999.9", rails(spacingTooBig), "content.rails[0].spacingMm",
                        "value.out_of_range", Map.of("min", 0.0, "max", 99999.9)),
                err("negative rail spacing", rails(spacingNegative), "content.rails[0].spacingMm",
                        "value.out_of_range", Map.of("min", 0.0, "max", 99999.9)));
    }

    private static List<Error> elementRules() {
        return List.of(
                err("5 poles on 1 module", elements(breaker(10, 0, 1, 5)), "content.rails[0].elements[0].poles",
                        "device.pole_count", Map.of("max", 4, "perModule", 4)),
                err("device without poles", elements(breaker(10, 0, 1, 0)), "content.rails[0].elements[0].poles",
                        "device.pole_count", Map.of("max", 4, "perModule", 4)),
                err("contactor with 4 poles on 1 module",
                        elements(device(10, 0, 1, DeviceStyle.CONTACTOR, true, 4)),
                        "content.rails[0].elements[0].poles", "device.pole_count_coil", Map.of("max", 3)),
                err("impulse relay with 4 poles on 1 module",
                        elements(device(10, 0, 1, DeviceStyle.IMPULSE_RELAY, true, 4)),
                        "content.rails[0].elements[0].poles", "device.pole_count_coil", Map.of("max", 3)),
                err("label of 17 characters", elements(labelled(breaker(10, 0, 1, 1), repeat("a", 17), "")),
                        "content.rails[0].elements[0].label", "value.too_long", Map.of("max", 16)),
                err("marking of 7 characters", elements(labelled(breaker(10, 0, 1, 1), "", repeat("m", 7))),
                        "content.rails[0].elements[0].marking", "value.too_long", Map.of("max", 6)),
                err("ATS 1 module wide", elements(ats(10, 0, 1, AtsState.A, 1)),
                        "content.rails[0].elements[0].widthModules", "ats.too_narrow", Map.of("min", 2)),
                err("surge protector without phases", elements(accessory(10, 0, 2, AccessoryType.SPD, 0)),
                        "content.rails[0].elements[0].phases", "accessory.phases_required"),
                err("socket with phases 1", elements(accessory(10, 0, 3, AccessoryType.SOCKET, 1)),
                        "content.rails[0].elements[0].phases", "accessory.phases_forbidden"));
    }

    private static List<Error> busbarRules() {
        List<app.electrical.core.model.Busbar> thirtyOne = IntStream.range(0, 31)
                .mapToObj(i -> busbar(50 + i, BusbarType.L, 10, 2)).toList();
        return List.of(
                err("busbar anchored on an unknown element",
                        busbarOver(devices(2), busbar(50, BusbarType.L, 999, 2)),
                        "content.rails[0].busbars[0].firstElementId", "busbar.anchor_missing"),
                err("busbar anchored on an ATS",
                        busbarOver(List.of(ats(10, 0, 2, AtsState.A, 1), breaker(11, 2, 1, 1)),
                                busbar(50, BusbarType.L, 10, 2)),
                        "content.rails[0].busbars[0].firstElementId", "busbar.anchor_not_device"),
                err("busbar anchored on an accessory",
                        busbarOver(List.of(accessory(10, 0, 3, AccessoryType.SOCKET, 0), breaker(11, 3, 1, 1)),
                                busbar(50, BusbarType.L, 10, 2)),
                        "content.rails[0].busbars[0].firstElementId", "busbar.anchor_not_device"),
                err("busbar anchored on a contactor",
                        busbarOver(List.of(device(10, 0, 1, DeviceStyle.CONTACTOR, true, 2), breaker(11, 1, 1, 1)),
                                busbar(50, BusbarType.L, 10, 2)),
                        "content.rails[0].busbars[0].firstElementId", "busbar.anchor_has_coil"),
                err("busbar count 1", busbarOver(devices(2), busbar(50, BusbarType.L, 10, 1)),
                        "content.rails[0].busbars[0].count", "value.out_of_range", Map.of("min", 2, "max", 60)),
                err("busbar count 61", busbarOver(devices(2), busbar(50, BusbarType.L, 10, 61)),
                        "content.rails[0].busbars[0].count", "value.out_of_range", Map.of("min", 2, "max", 60)),
                err("busbar longer than the rail items", busbarOver(devices(2), busbar(50, BusbarType.L, 10, 3)),
                        "content.rails[0].busbars[0].count", "busbar.too_few", Map.of("count", 3)),
                err("ATS in the way of a busbar",
                        busbarOver(List.of(breaker(10, 0, 1, 1), ats(11, 1, 2, AtsState.A, 1)),
                                busbar(50, BusbarType.L, 10, 2)),
                        "content.rails[0].busbars[0].count", "busbar.foreign_item"),
                err("terminal block in the way of a busbar",
                        rails(rail(1, List.of(breaker(10, 0, 1, 1), breaker(12, 2, 1, 1)),
                                List.of(block(700, 1, 1, 2)), List.of(busbar(50, BusbarType.L, 10, 3)))),
                        "content.rails[0].busbars[0].count", "busbar.foreign_item"),
                err("free module inside a busbar",
                        busbarOver(List.of(breaker(10, 0, 1, 1), breaker(11, 2, 1, 1)), busbar(50, BusbarType.L, 10, 2)),
                        "content.rails[0].busbars[0].count", "busbar.gap"),
                err("contactor covered by a busbar",
                        busbarOver(List.of(breaker(10, 0, 1, 1), device(11, 1, 1, DeviceStyle.CONTACTOR, true, 2)),
                                busbar(50, BusbarType.L, 10, 2)),
                        "content.rails[0].busbars[0].count", "busbar.coil_device"),
                err("mixed sidesSwapped under a busbar",
                        busbarOver(List.of(breaker(10, 0, 1, 1), swapped(breaker(11, 1, 1, 1))),
                                busbar(50, BusbarType.L3, 10, 2)),
                        "content.rails[0].busbars[0]", "busbar.mixed_sides"),
                err("device covered by two busbars",
                        busbarOver(devices(4), busbar(50, BusbarType.L, 10, 2), busbar(51, BusbarType.L, 11, 2)),
                        "content.rails[0].busbars[1].firstElementId", "busbar.already_covered"),
                err("31 busbars on one rail", busbarOver(devices(2), thirtyOne.toArray(
                        app.electrical.core.model.Busbar[]::new)), "content.rails[0].busbars", "busbars.too_many",
                        Map.of("max", 30)));
    }

    private static PanelContent endTo(PanelContent c, app.electrical.core.model.Endpoint end) {
        return wired(c, wire(100, source(1), end));
    }

    private static List<Error> endpointRules() {
        String end = "content.wires[0].end";
        PanelContent oneBreaker = elements(breaker(10, 0, 1, 1));
        PanelContent contactor = elements(device(10, 0, 2, DeviceStyle.CONTACTOR, true, 2));
        PanelContent ats1 = elements(ats(10, 0, 2, AtsState.A, 1));
        PanelContent ats3 = elements(ats(10, 0, 4, AtsState.A, 3));
        PanelContent socket = elements(accessory(10, 0, 3, AccessoryType.SOCKET, 0));
        PanelContent spd = elements(accessory(10, 0, 2, AccessoryType.SPD, 1));
        PanelContent lamp1 = elements(accessory(10, 0, 1, AccessoryType.LAMP, 1));
        PanelContent railBlock = rails(rail(1, List.of(), List.of(block(700, 0, 1, 3)), List.of()));
        PanelContent rowBlock = withRows(base(), List.of(block(700, 0, 1, 2)), List.of());
        PanelContent busbarL = busbarOver(devices(2), busbar(50, BusbarType.L, 10, 2));
        PanelContent busbarLN = busbarOver(devices(2), busbar(50, BusbarType.LN, 10, 2));
        PanelContent busbarL3 = busbarOver(devices(2), busbar(50, BusbarType.L3, 10, 2));
        PanelContent busbarL3N = busbarOver(devices(2), busbar(50, BusbarType.L3N, 10, 2));
        return List.of(
                err("pole endpoint on an unknown element", endTo(base(), in(999, 0)), end,
                        "endpoint.element_unknown"),
                err("coil terminal on a breaker", endTo(oneBreaker, coil(10, 0)), end, "endpoint.terminal_unknown"),
                err("pole input index past the poles", endTo(oneBreaker, in(10, 1)), end + ".poleIndex",
                        "value.out_of_range", Map.of("min", 0, "max", 0)),
                err("negative pole index", endTo(oneBreaker, out(10, -1)), end + ".poleIndex", "value.out_of_range",
                        Map.of("min", 0, "max", 0)),
                err("coil index 2", endTo(contactor, coil(10, 2)), end + ".poleIndex", "value.out_of_range",
                        Map.of("min", 0, "max", 1)),
                err("1-phase ATS input 4", endTo(ats1, in(10, 4)), end + ".poleIndex", "value.out_of_range",
                        Map.of("min", 0, "max", 3)),
                err("1-phase ATS output 2", endTo(ats1, out(10, 2)), end + ".poleIndex", "value.out_of_range",
                        Map.of("min", 0, "max", 1)),
                err("3-phase ATS input 8", endTo(ats3, in(10, 8)), end + ".poleIndex", "value.out_of_range",
                        Map.of("min", 0, "max", 7)),
                err("3-phase ATS output 4", endTo(ats3, out(10, 4)), end + ".poleIndex", "value.out_of_range",
                        Map.of("min", 0, "max", 3)),
                err("socket output terminal", endTo(socket, out(10, 4)), end, "endpoint.terminal_unknown"),
                err("SPD PE on the input side", endTo(spd, in(10, 4)), end, "endpoint.terminal_unknown"),
                err("1-phase lamp L2 terminal", endTo(lamp1, in(10, 1)), end, "endpoint.terminal_unknown"),
                err("lamp coil terminal", endTo(lamp1, coil(10, 0)), end, "endpoint.terminal_unknown"),
                err("terminal of an unknown block", endTo(base(), tb(999, 0, ContactSide.LEFT)), end,
                        "endpoint.block_unknown"),
                err("terminal index past the block", endTo(railBlock, tb(700, 3, ContactSide.LEFT)),
                        end + ".terminalIndex", "value.out_of_range", Map.of("min", 0, "max", 2)),
                err("top contact side on a rail block", endTo(railBlock, tb(700, 0, ContactSide.TOP)),
                        end + ".contactSide", "endpoint.contact_side_rail"),
                err("left contact side on a row block", endTo(rowBlock, tb(700, 0, ContactSide.LEFT)),
                        end + ".contactSide", "endpoint.contact_side_row"),
                err("feed of an unknown busbar", endTo(base(), feed(999, 0)), end, "endpoint.busbar_unknown"),
                err("L busbar feed 1", endTo(busbarL, feed(50, 1)), end + ".feedIndex", "value.out_of_range",
                        Map.of("min", 0, "max", 0)),
                err("LN busbar feed 2", endTo(busbarLN, feed(50, 2)), end + ".feedIndex", "value.out_of_range",
                        Map.of("min", 0, "max", 1)),
                err("L3 busbar feed 1 (N)", endTo(busbarL3, feed(50, 1)), end + ".feedIndex",
                        "endpoint.feed_unknown"),
                err("L3N busbar feed 4", endTo(busbarL3N, feed(50, 4)), end + ".feedIndex", "value.out_of_range",
                        Map.of("min", 0, "max", 3)),
                err("unknown cable wire", endTo(base(), cableWire(999)), end, "endpoint.cable_wire_unknown"),
                err("start of an unknown cable wire", wired(base(), wire(100, cableWire(999), source(1))),
                        "content.wires[0].start", "endpoint.cable_wire_unknown"));
    }

    private static List<Error> wireRules() {
        PanelContent rowBlock = withRows(base(), List.of(block(700, 0, 1, 2)), List.of());
        List<Wire> manyWires = IntStream.range(0, 5001).mapToObj(i -> wire(3000 + i, source(1), source(2))).toList();
        List<Wire> bendy = IntStream.range(0, 401).mapToObj(i -> wire(3000 + i, source(1), source(2), bends(50)))
                .toList();
        return List.of(
                err("wire from a cable wire to itself", wired(base(), wire(100, source(1), source(1))),
                        "content.wires[0].end", "wire.same_ends"),
                err("row contact top to bottom is the same node",
                        wired(rowBlock, wire(100, tb(700, 1, ContactSide.TOP), tb(700, 1, ContactSide.BOTTOM))),
                        "content.wires[0].end", "wire.same_ends"),
                err("51 bends on a wire", wired(base(), wire(100, source(1), source(2), bends(51))),
                        "content.wires[0].bends", "bends.too_many_per_wire", Map.of("max", 50)),
                err("negative bend x", wired(base(), wire(100, source(1), source(2), List.of(new Bend(-1, 0)))),
                        "content.wires[0].bends[0].x", "value.out_of_range", Map.of("min", 0.0, "max", 99999.9)),
                err("bend y past the range", wired(base(), wire(100, source(1), source(2),
                        List.of(new Bend(0, 1_000_000)))), "content.wires[0].bends[0].y", "value.out_of_range",
                        Map.of("min", 0.0, "max", 99999.9)),
                err("5001 wires", withWires(base(), manyWires), "content.wires", "wires.too_many",
                        Map.of("max", 5000)),
                err("20050 bends on the panel", withWires(base(), bendy), "content.wires", "bends.too_many_total",
                        Map.of("max", 20000)),
                err("malformed wire id", wired(base(), new Wire("x", app.electrical.core.model.WireColour.RED,
                        app.electrical.core.model.CrossSection.MM2_1, source(1), source(2), List.of())),
                        "content.wires[0].id", "id.invalid"),
                err("two wires share an id", withWires(base(), wire(100, source(1), source(2)),
                        wire(100, source(1), source(3))), "content.wires[1].id", "id.duplicate"));
    }

    private static List<Error> nameRules() {
        return List.of(
                name("empty name", "", "name.blank", NONE),
                name("blank name", "  \t ", "name.blank", NONE),
                name("leading space", " a", "name.surrounding_whitespace", NONE),
                name("trailing space", "a ", "name.surrounding_whitespace", NONE),
                name("trailing em space", "a\u2003", "name.surrounding_whitespace", NONE),
                name("surrounding no-break space", " a", "name.surrounding_whitespace", NONE),
                name("control character inside", "a\u0001b", "name.control_characters", NONE),
                name("tab inside", "a\tb", "name.control_characters", NONE),
                name("101 characters", repeat("a", 101), "name.too_long", Map.of("max", 100)),
                name("101 code points of astral characters", repeat("😀", 101), "name.too_long",
                        Map.of("max", 100)),
                name("101 characters counted after NFC", repeat("e\u0301", 101), "name.too_long",
                        Map.of("max", 100)),
                name("unpaired high surrogate", "a\ud800b", "name.invalid_encoding", NONE),
                name("unpaired low surrogate", "\udc00", "name.invalid_encoding", NONE),
                name("surrogates in the wrong order", "\udc00\ud800", "name.invalid_encoding", NONE),
                name("trailing high surrogate after a pair", "😀\ud83d", "name.invalid_encoding", NONE));
    }

    public static List<Valid> valids() {
        List<Valid> list = new ArrayList<>();
        list.add(ok("an empty panel", base()));
        list.add(ok("element ends exactly at the rail end", elements(breaker(10, 58, 2, 1))));
        list.add(ok("adjacent elements", elements(breaker(10, 0, 2, 1), breaker(11, 2, 1, 1))));
        list.add(ok("rail block next to an element", rails(rail(1, List.of(breaker(10, 0, 1, 1)),
                List.of(block(700, 1, 1, 12)), List.of()))));
        list.add(ok("4 poles on 1 module", elements(breaker(10, 0, 1, 4))));
        list.add(ok("3-pole contactor on 1 module", elements(device(10, 0, 1, DeviceStyle.CONTACTOR, true, 3))));
        list.add(ok("2 modules with 8 poles", elements(breaker(10, 0, 2, 8))));
        list.add(ok("ATS on 2 modules, 1 and 3 phases", elements(ats(10, 0, 2, AtsState.OFF, 1),
                ats(11, 2, 4, AtsState.B, 3))));
        list.add(ok("accessories of every type", elements(accessory(10, 0, 2, AccessoryType.SPD, 3),
                accessory(11, 2, 3, AccessoryType.SOCKET, 0), accessory(12, 5, 1, AccessoryType.LAMP, 1))));
        list.add(ok("label of 16 and marking of 6 code points", elements(labelled(breaker(10, 0, 1, 1),
                repeat("😀", 16), repeat("m", 6)))));
        list.add(ok("row blocks at the row end", withRows(base(), List.of(block(700, 58, 2, 4)),
                List.of(block(701, 59, 1, 1), block(702, 0, 3, 5)))));
        list.add(ok("row block with 60 terminals", withRows(base(), List.of(block(700, 0, 30, 60)), List.of())));
        list.add(ok("60 one-module blocks in a row", withRows(base(),
                IntStream.range(0, 60).mapToObj(i -> block(700 + i, i, 1, 1)).toList(), List.of())));
        list.add(ok("8 rails", withRails(base(),
                IntStream.range(0, 8).mapToObj(i -> rail(100 + i)).toArray(Rail[]::new))));
        list.add(ok("cable with 4 wires and boundary numbers", withCable(new InputCable(id(900), repeat("x", 16),
                999_999, 99_999, 99_999, Panels.inputCable(900, 4).wires()))));
        list.add(ok("cable numbers with the allowed decimals (tenths, hundredths, hundredths)", withCable(cable(2305, 5012, 250))));
        list.add(ok("rail spacing 0 and 99999.9", rails(new Rail(id(5001), 0, List.of(), List.of(), List.of()),
                new Rail(id(5002), 999_999, List.of(), List.of(), List.of()))));
        list.add(ok("output cable of 255 characters description", withCables(base(), base().inputCables(),
                List.of(new OutputCable(id(500), repeat("l", 16), repeat("d", 255),
                        app.electrical.core.model.OutputLoad.LIGHTING, Panels.outputCable(500, 501, 4).wires())))));
        list.add(ok("busbar over three devices", busbarOver(devices(3), busbar(50, BusbarType.L, 10, 3))));
        list.add(ok("two busbars side by side", busbarOver(devices(4), busbar(50, BusbarType.L, 10, 2),
                busbar(51, BusbarType.LN, 12, 2))));
        list.add(ok("busbar over swapped devices", busbarOver(List.of(swapped(breaker(10, 0, 1, 1)),
                swapped(breaker(11, 1, 1, 1))), busbar(50, BusbarType.L3N, 10, 2))));
        list.add(ok("30 busbars on a rail", busbarOver(IntStream.range(0, 60).<Element>mapToObj(
                i -> breaker(10 + i, i, 1, 1)).toList(), IntStream.range(0, 30).mapToObj(
                        i -> busbar(500 + i, BusbarType.L, 10 + 2 * i, 2)).toArray(app.electrical.core.model.Busbar[]::new))));
        list.add(ok("valid terminals of every element kind", withWires(
                elements(breaker(10, 0, 1, 2), device(11, 1, 2, DeviceStyle.CONTACTOR, true, 2),
                        ats(12, 3, 4, AtsState.A, 3), accessory(13, 7, 2, AccessoryType.SPD, 1),
                        accessory(14, 9, 3, AccessoryType.SOCKET, 0), accessory(15, 12, 1, AccessoryType.LAMP, 3)),
                wire(100, source(1), in(10, 1)), wire(101, out(10, 0), coil(11, 1)),
                wire(102, source(2), in(12, 7)), wire(103, out(12, 3), out(13, 4)),
                wire(104, in(14, 4), in(14, 0)), wire(105, in(15, 2), in(15, 3)))));
        list.add(ok("valid block and busbar endpoints", withWires(withRows(
                rails(rail(1, devices(2), List.of(block(700, 2, 1, 12)), List.of(busbar(50, BusbarType.L3, 10, 2))),
                        rail(2, List.of(breaker(20, 0, 1, 1), breaker(21, 1, 1, 1)),
                                List.of(busbar(51, BusbarType.LN, 20, 2)))),
                List.of(block(701, 0, 1, 2)), List.of(block(702, 0, 1, 1))),
                wire(100, source(1), feed(50, 3)), wire(101, source(2), tb(700, 11, ContactSide.RIGHT)),
                wire(102, tb(701, 1, ContactSide.BOTTOM), tb(702, 0, ContactSide.TOP)),
                wire(103, source(3), feed(51, 1)))));
        list.add(ok("50 bends at the coordinate limits", withWires(base(), wire(100, source(1), source(2),
                IntStream.range(0, 50).mapToObj(i -> new Bend(i % 2 == 0 ? 0 : 999_999, 999_999)).toList()))));
        list.add(ok("wires with identical bends and different ids", withWires(base(),
                wire(100, source(1), source(2)), wire(101, source(1), source(2)))));
        list.add(ok("layout version 1 and a 1 module rail width", withRailWidth(base(), 1)));
        return list;
    }

    public static List<Valid> validNames() {
        return List.of(
                new Valid("plain name", Panels.panel("Щит 1", base())),
                new Valid("100 characters", Panels.panel(repeat("a", 100), base())),
                new Valid("100 astral code points", Panels.panel(repeat("😀", 100), base())),
                new Valid("inner spaces", Panels.panel("a  b", base())),
                new Valid("100 characters that are 200 chars before NFC", Panels.panel(repeat("e\u0301", 100), base())),
                new Valid("a valid surrogate pair", Panels.panel("\ud83d\ude00", base())));
    }
}
