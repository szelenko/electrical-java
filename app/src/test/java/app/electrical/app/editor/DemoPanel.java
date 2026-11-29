package app.electrical.app.editor;

import app.electrical.core.editor.BlockCommands;
import app.electrical.core.editor.BusbarCommands;
import app.electrical.core.editor.CableCommands;
import app.electrical.core.editor.Command;
import app.electrical.core.editor.CommandResult;
import app.electrical.core.editor.EditorSession;
import app.electrical.core.editor.ElementCommands;
import app.electrical.core.editor.InputCablePatch;
import app.electrical.core.editor.RailCommands;
import app.electrical.core.editor.Routes;
import app.electrical.core.editor.WireCommands;
import app.electrical.core.geometry.PanelLayout;
import app.electrical.core.geometry.Pt;
import app.electrical.core.model.Accessory;
import app.electrical.core.model.AccessoryPhases;
import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.Ats;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.ContactSide;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.Device;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.OutputLoad;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Phases;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import java.util.List;
import java.util.Locale;

/**
 * The demonstration panel of the documentation screenshots, built with the same commands the editor uses (so it is
 * always a valid panel): two rails, an ATS fed by two input cables, a voltage relay, an RCD, a busbar over three
 * breakers and an RCBO, a contactor, a lamp, a socket, a surge protector, rail and row terminal blocks, three output
 * cables and wires with bends. {@link #shortCircuit} is one more wire that makes a short circuit.
 */
final class DemoPanel {

    /** The ids the screenshots select. */
    record Ids(String rail1, String rail2, String ats, String spd, String relay, String rcd, String breaker1,
               String breaker2, String breaker3, String rcbo, String contactor, String lamp, String socket,
               String railBlock, String rowBlock, String busbar, String mains, String generator, String kitchen,
               String lighting, String boiler, String wireSelected, String wireShort) {
    }

    private final EditorSession session;
    private int counter;
    private final boolean uk;
    final Ids ids;

    private DemoPanel(PanelContent initial, boolean uk) {
        this.session = new EditorSession(initial, false);
        this.uk = uk;
        this.ids = build();
    }

    static DemoPanel of(PanelContent initial, Locale locale) {
        return new DemoPanel(initial, locale.getLanguage().equals("uk"));
    }

    PanelContent content() {
        return session.content();
    }

    private String id() {
        return "00000000-0000-4000-8000-" + String.format("%012d", ++counter);
    }

    private String t(String uk, String en) {
        return this.uk ? uk : en;
    }

    private void run(Command command) {
        CommandResult result = session.apply(command, "demo");
        if (result instanceof CommandResult.Rejected rejected) {
            throw new IllegalStateException("Demo panel command rejected: " + rejected);
        }
    }

    private Endpoint.PoleTerminal pole(String element, int index, PoleSide side) {
        return new Endpoint.PoleTerminal(element, index, side);
    }

    private void wire(String id, Endpoint from, Endpoint to, WireColour colour, CrossSection section) {
        PanelContent content = session.content();
        Wire probe = new Wire(id, colour, section, from, to, List.of());
        List<Pt> route = Routes.autoRouteFor(PanelLayout.compute(content), probe).orElseThrow();
        run(WireCommands.addWire(new WireCommands.NewWire(id, from, to, colour, section, route)));
    }

    private Ids build() {
        PanelContent start = session.content();
        InputCable defaultInput = start.inputCables().get(0);
        String mains = defaultInput.id();
        String mainsL = defaultInput.wires().get(0).id();
        String mainsN = defaultInput.wires().get(1).id();
        run(CableCommands.updateInputCable(mains, InputCablePatch.none().withLabel(t("Мережа", "Mains"))));

        String generator = id();
        String genL = id();
        String genN = id();
        run(CableCommands.addInputCable(new InputCable(generator, t("Генератор", "Generator"), 2300, 5000, 250,
                List.of(new CableWire(genL, WireColour.BROWN), new CableWire(genN, WireColour.BLUE)))));

        String kitchen = id();
        String kitchenL = id();
        String kitchenN = id();
        String lighting = id();
        String lightingL = id();
        String lightingN = id();
        String boiler = id();
        String boilerL = id();
        String boilerN = id();
        run(CableCommands.addOutputCable(new OutputCable(kitchen, "XS1", t("Розетки кухні", "Kitchen sockets"),
                OutputLoad.SOCKET, List.of(new CableWire(kitchenL, WireColour.BROWN),
                        new CableWire(kitchenN, WireColour.BLUE)))));
        run(CableCommands.addOutputCable(new OutputCable(lighting, "EL1", t("Освітлення", "Lighting"),
                OutputLoad.LIGHTING, List.of(new CableWire(lightingL, WireColour.BROWN),
                        new CableWire(lightingN, WireColour.BLUE)))));
        run(CableCommands.addOutputCable(new OutputCable(boiler, "M1", t("Бойлер", "Water heater"),
                OutputLoad.SOCKET, List.of(new CableWire(boilerL, WireColour.BROWN),
                        new CableWire(boilerN, WireColour.BLUE)))));

        run(RailCommands.setRailWidth(20));
        String rail1 = id();
        String rail2 = id();
        run(RailCommands.addRail(rail1, 600));
        run(RailCommands.addRail(rail2, 1300));

        String ats = id();
        String spd = id();
        String relay = id();
        String rcd = id();
        run(ElementCommands.addElement(rail1, new Ats(ats, 0, 2, t("АВР", "ATS"), "SA1", false, AtsState.A, Phases.ONE)));
        run(ElementCommands.addElement(rail1, new Accessory(spd, 3, 2, t("ПЗІП", "SPD"), "FV1", false,
                AccessoryType.SPD, AccessoryPhases.ONE)));
        run(ElementCommands.addElement(rail1, device(DeviceStyle.VOLTAGE_RELAY, relay, 6, t("РН", "VR"), "KV1")));
        run(ElementCommands.addElement(rail1, device(DeviceStyle.RCD, rcd, 9, t("ПЗВ", "RCD"), "QD1")));

        String b1 = id();
        String b2 = id();
        String b3 = id();
        String rcbo = id();
        String contactor = id();
        String lamp = id();
        String socket = id();
        run(ElementCommands.addElement(rail2, device(DeviceStyle.BREAKER, b1, 0, "C16", "QF1")));
        run(ElementCommands.addElement(rail2, device(DeviceStyle.BREAKER, b2, 1, "C10", "QF2")));
        run(ElementCommands.addElement(rail2, device(DeviceStyle.BREAKER, b3, 2, "C16", "QF3")));
        run(ElementCommands.addElement(rail2, device(DeviceStyle.RCBO, rcbo, 3, "C20", "QF4")));
        run(ElementCommands.addElement(rail2, device(DeviceStyle.CONTACTOR, contactor, 6, "KM1", "")));
        run(ElementCommands.addElement(rail2, new Accessory(lamp, 8, 1, "HL1", "", false, AccessoryType.LAMP,
                AccessoryPhases.ONE)));
        run(ElementCommands.addElement(rail2, new Accessory(socket, 10, 3, "XS2", "", false, AccessoryType.SOCKET,
                AccessoryPhases.NONE)));
        String busbar = id();
        run(BusbarCommands.addBusbar(busbar, BusbarType.LN, b1));

        String railBlock = id();
        String rowBlock = id();
        run(BlockCommands.addBlock(rail2, new TerminalBlock(railBlock, 14, 1, 4, ItemColour.GREEN_YELLOW, "PE")));
        run(BlockCommands.addRowBlock(Row.BOTTOM, new TerminalBlock(rowBlock, 4, 3, 6, ItemColour.BLUE, "N")));

        // power: sources -> ATS -> voltage relay -> RCD -> busbar
        Endpoint.CableWireRef mL = new Endpoint.CableWireRef(mainsL);
        wire(id(), mL, pole(ats, 0, PoleSide.INPUT), WireColour.BROWN, CrossSection.MM2_4);
        wire(id(), new Endpoint.CableWireRef(mainsN), pole(ats, 1, PoleSide.INPUT), WireColour.BLUE, CrossSection.MM2_4);
        wire(id(), new Endpoint.CableWireRef(genL), pole(ats, 2, PoleSide.INPUT), WireColour.BROWN, CrossSection.MM2_2_5);
        wire(id(), new Endpoint.CableWireRef(genN), pole(ats, 3, PoleSide.INPUT), WireColour.BLUE, CrossSection.MM2_2_5);
        wire(id(), pole(ats, 0, PoleSide.OUTPUT), pole(relay, 0, PoleSide.INPUT), WireColour.BROWN, CrossSection.MM2_4);
        wire(id(), pole(ats, 1, PoleSide.OUTPUT), pole(relay, 1, PoleSide.INPUT), WireColour.BLUE, CrossSection.MM2_4);
        wire(id(), pole(relay, 0, PoleSide.OUTPUT), pole(rcd, 0, PoleSide.INPUT), WireColour.BROWN, CrossSection.MM2_4);
        wire(id(), pole(relay, 1, PoleSide.OUTPUT), pole(rcd, 1, PoleSide.INPUT), WireColour.BLUE, CrossSection.MM2_4);
        wire(id(), pole(ats, 0, PoleSide.OUTPUT), pole(spd, 0, PoleSide.INPUT), WireColour.BROWN, CrossSection.MM2_2_5);
        wire(id(), pole(ats, 1, PoleSide.OUTPUT), pole(spd, 3, PoleSide.INPUT), WireColour.BLUE, CrossSection.MM2_2_5);
        wire(id(), pole(spd, 4, PoleSide.OUTPUT), new Endpoint.BlockTerminal(railBlock, 0, ContactSide.LEFT),
                WireColour.GREEN_YELLOW, CrossSection.MM2_2_5);
        wire(id(), pole(rcd, 0, PoleSide.OUTPUT), new Endpoint.BusbarFeed(busbar, 0), WireColour.BROWN, CrossSection.MM2_6);
        wire(id(), pole(rcd, 1, PoleSide.OUTPUT), new Endpoint.BusbarFeed(busbar, 1), WireColour.BLUE, CrossSection.MM2_6);

        // consumers
        String selected = id();
        wire(selected, pole(b1, 0, PoleSide.OUTPUT), new Endpoint.CableWireRef(kitchenL), WireColour.BROWN, CrossSection.MM2_2_5);
        wire(id(), pole(b2, 0, PoleSide.OUTPUT), new Endpoint.CableWireRef(lightingL), WireColour.BROWN, CrossSection.MM2_1_5);
        wire(id(), pole(b2, 0, PoleSide.OUTPUT), pole(lamp, 0, PoleSide.INPUT), WireColour.BROWN, CrossSection.MM2_1_5);
        wire(id(), pole(b3, 0, PoleSide.OUTPUT), pole(socket, 0, PoleSide.INPUT), WireColour.BROWN, CrossSection.MM2_2_5);
        wire(id(), pole(rcbo, 0, PoleSide.OUTPUT), pole(contactor, 0, PoleSide.INPUT), WireColour.BROWN, CrossSection.MM2_2_5);
        wire(id(), pole(contactor, 0, PoleSide.OUTPUT), new Endpoint.CableWireRef(boilerL), WireColour.BROWN, CrossSection.MM2_2_5);
        wire(id(), new Endpoint.BlockTerminal(railBlock, 1, ContactSide.RIGHT), pole(socket, 4, PoleSide.INPUT),
                WireColour.GREEN_YELLOW, CrossSection.MM2_2_5);
        // the neutral bar (bottom terminal row)
        wire(id(), pole(rcbo, 1, PoleSide.OUTPUT), new Endpoint.BlockTerminal(rowBlock, 0, ContactSide.TOP),
                WireColour.BLUE, CrossSection.MM2_4);
        wire(id(), pole(socket, 3, PoleSide.INPUT), new Endpoint.BlockTerminal(rowBlock, 4, ContactSide.TOP),
                WireColour.BLUE, CrossSection.MM2_2_5);
        wire(id(), pole(lamp, 3, PoleSide.INPUT), new Endpoint.BlockTerminal(rowBlock, 5, ContactSide.TOP),
                WireColour.BLUE, CrossSection.MM2_1_5);
        wire(id(), new Endpoint.BlockTerminal(rowBlock, 1, ContactSide.BOTTOM), new Endpoint.CableWireRef(kitchenN),
                WireColour.BLUE, CrossSection.MM2_2_5);
        wire(id(), new Endpoint.BlockTerminal(rowBlock, 2, ContactSide.BOTTOM), new Endpoint.CableWireRef(lightingN),
                WireColour.BLUE, CrossSection.MM2_1_5);
        wire(id(), new Endpoint.BlockTerminal(rowBlock, 3, ContactSide.BOTTOM), new Endpoint.CableWireRef(boilerN),
                WireColour.BLUE, CrossSection.MM2_2_5);

        String wireShort = id();
        return new Ids(rail1, rail2, ats, spd, relay, rcd, b1, b2, b3, rcbo, contactor, lamp, socket, railBlock,
                rowBlock, busbar, mains, generator, kitchen, lighting, boiler, selected, wireShort);
    }

    private static Device device(DeviceStyle style, String id, int offset, String label, String marking) {
        Device base = app.electrical.core.editor.Creation.newDevice(style, id, offset, Phases.ONE);
        return new Device(id, offset, base.widthModules(), label, marking, false, style, true, base.poles());
    }

    /**
     * The command of the deliberate short circuit: a wire between the two inputs of source B of the ATS, which joins
     * the generator's phase and neutral (the group stays small: three wires).
     */
    Command shortCircuit() {
        PanelContent content = session.content();
        Endpoint from = pole(ids.ats(), 2, PoleSide.INPUT);
        Endpoint to = pole(ids.ats(), 3, PoleSide.INPUT);
        Wire probe = new Wire(ids.wireShort(), WireColour.RED, CrossSection.MM2_2_5, from, to, List.of());
        List<Pt> route = Routes.autoRouteFor(PanelLayout.compute(content), probe).orElseThrow();
        return WireCommands.addWire(new WireCommands.NewWire(ids.wireShort(), from, to, WireColour.RED,
                CrossSection.MM2_2_5, route));
    }
}
