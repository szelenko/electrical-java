package app.electrical.app.testing;

import app.electrical.core.model.CableSide;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.Device;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.PanelMetadata;
import app.electrical.core.model.Pole;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Rail;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import java.time.Instant;
import java.util.List;

/** Small valid panels for the UI-side tests (own copies, independent of the production defaults). */
public final class Sample {

    public static final String PANEL_ID = "00000000-0000-4000-8000-000000000777";
    public static final String CABLE_WIRE_1 = "00000000-0000-4000-8000-000000000001";
    public static final String CABLE_WIRE_2 = "00000000-0000-4000-8000-000000000002";
    public static final String DEVICE = "00000000-0000-4000-8000-000000000200";

    private Sample() {
    }

    private static String id(int n) {
        return String.format("00000000-0000-4000-8000-%012d", n);
    }

    private static InputCable cable() {
        return new InputCable(id(900), "", 2300, 5000, 400,
                List.of(new CableWire(CABLE_WIRE_1, WireColour.BROWN), new CableWire(CABLE_WIRE_2, WireColour.BLUE)));
    }

    private static Rail rail() {
        Device breaker = new Device(DEVICE, 6, 2, "Q1", "", false, DeviceStyle.BREAKER, true,
                List.of(new Pole(false), new Pole(false)));
        return new Rail(id(5001), 1500, List.of(breaker), List.of(), List.of());
    }

    private static Wire wire(String wireId, String cableWire, int pole) {
        return new Wire(wireId, WireColour.BROWN, CrossSection.MM2_2_5, new Endpoint.CableWireRef(cableWire),
                new Endpoint.PoleTerminal(DEVICE, pole, PoleSide.INPUT), List.of());
    }

    /** One input cable, one rail with a breaker and one wire from the cable to the breaker: valid, no short circuit. */
    public static PanelContent content() {
        return new PanelContent(60, CableSide.TOP, CableSide.BOTTOM, List.of(cable()), List.of(), List.of(), List.of(),
                List.of(rail()), List.of(wire(id(100), CABLE_WIRE_1, 0)));
    }

    /** Both input wires on the same breaker input: two sources joined, a short circuit. */
    public static PanelContent shortCircuit() {
        return new PanelContent(60, CableSide.TOP, CableSide.BOTTOM, List.of(cable()), List.of(), List.of(), List.of(),
                List.of(rail()), List.of(wire(id(100), CABLE_WIRE_1, 0), wire(id(101), CABLE_WIRE_2, 0)));
    }

    public static StoredPanel stored(String name, PanelContent content) {
        return new StoredPanel(new Panel(PANEL_ID, name, content), PanelMetadata.created(Instant.parse("2026-01-01T10:00:00Z")));
    }
}
