package app.electrical.core.storage;

import app.electrical.core.model.CableSide;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.Limits;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.WireColour;
import java.util.List;
import java.util.UUID;

/** The content of a freshly created panel: what the online edition creates (one default input cable). */
final class NewPanel {

    private NewPanel() {
    }

    /** Default rail width, input cable on top and output cables at the bottom, one 230 V / 50 Hz / 4 mm² input cable with brown and blue wires, nothing else. */
    static PanelContent content() {
        InputCable cable = new InputCable(UUID.randomUUID().toString(), "",
                Limits.DEFAULT_VOLTAGE_TENTHS, Limits.DEFAULT_FREQUENCY_HUNDREDTHS,
                Limits.DEFAULT_CABLE_CROSS_SECTION_HUNDREDTHS,
                List.of(new CableWire(UUID.randomUUID().toString(), WireColour.BROWN),
                        new CableWire(UUID.randomUUID().toString(), WireColour.BLUE)));
        return new PanelContent(Limits.DEFAULT_RAIL_WIDTH_MODULES, CableSide.TOP, CableSide.BOTTOM,
                List.of(cable), List.of(), List.of(), List.of(), List.of(), List.of());
    }
}
