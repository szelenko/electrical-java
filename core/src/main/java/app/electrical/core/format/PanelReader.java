package app.electrical.core.format;

import app.electrical.core.model.Accessory;
import app.electrical.core.model.AccessoryPhases;
import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.Ats;
import app.electrical.core.model.Bend;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.ContactSide;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.Device;
import app.electrical.core.model.Element;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.PanelMetadata;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.model.TrashState;
import app.electrical.core.model.Phases;
import app.electrical.core.model.Pole;
import app.electrical.core.model.Rail;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.OutputLoad;
import app.electrical.core.model.PoleSide;

/** Maps the JSON tree of a panel file (format version 1) to the model and its metadata. */
final class PanelReader {

    private PanelReader() {
    }

    static StoredPanel panel(JsonNodes root) {
        return root.object(n -> {
            n.field("formatVersion").integer();
            String id = n.field("id").string();
            String name = n.field("name").anyString();
            var createdAt = n.field("createdAt").instant();
            var updatedAt = n.field("updatedAt").instant();
            TrashState trash = n.has("trashedAt")
                    ? new TrashState.Trashed(n.field("trashedAt").instant())
                    : new TrashState.Active();
            Panel panel = new Panel(id, name, n.field("content").object(PanelReader::content));
            return new StoredPanel(panel, new PanelMetadata(createdAt, updatedAt, trash));
        });
    }

    private static PanelContent content(JsonNodes n) {
        return new PanelContent(
                n.field("railWidthModules").integer(),
                n.field("inputCableSide").code(CableSide.class),
                n.field("outputCableSide").code(CableSide.class),
                n.field("inputCables").objects(PanelReader::inputCable),
                n.field("outputCables").objects(PanelReader::outputCable),
                n.field("terminalRow").objects(PanelReader::terminalBlock),
                n.field("bottomTerminalRow").objects(PanelReader::terminalBlock),
                n.field("rails").objects(PanelReader::rail),
                n.field("wires").objects(PanelReader::wire));
    }

    private static CableWire cableWire(JsonNodes n) {
        return new CableWire(n.field("id").string(), n.field("colour").code(WireColour.class));
    }

    private static InputCable inputCable(JsonNodes n) {
        return new InputCable(
                n.field("id").string(),
                n.field("label").string(),
                n.field("voltageTenths").integer(),
                n.field("frequencyHundredths").integer(),
                n.field("crossSectionHundredths").integer(),
                n.field("wires").objects(PanelReader::cableWire));
    }

    private static OutputCable outputCable(JsonNodes n) {
        return new OutputCable(
                n.field("id").string(),
                n.field("label").string(),
                n.field("description").string(),
                n.field("load").code(OutputLoad.class),
                n.field("wires").objects(PanelReader::cableWire));
    }

    private static ItemColour itemColour(JsonNodes n) {
        return n.isNull() ? ItemColour.DEFAULT : ItemColour.of(n.code(WireColour.class));
    }

    private static TerminalBlock terminalBlock(JsonNodes n) {
        return new TerminalBlock(
                n.field("id").string(),
                n.field("offsetModules").integer(),
                n.field("widthModules").integer(),
                n.field("terminalCount").integer(),
                itemColour(n.field("colour")),
                n.field("label").string());
    }

    private static Rail rail(JsonNodes n) {
        return new Rail(
                n.field("id").string(),
                n.field("spacingTenths").integer(),
                n.field("elements").objects(PanelReader::element),
                n.field("terminalBlocks").objects(PanelReader::terminalBlock),
                n.field("busbars").objects(PanelReader::busbar));
    }

    private static Busbar busbar(JsonNodes n) {
        return new Busbar(
                n.field("id").string(),
                n.field("type").code(BusbarType.class),
                itemColour(n.field("colour")),
                n.field("firstElementId").string(),
                n.field("count").integer());
    }

    private static Phases phases(JsonNodes n) {
        int count = n.integer();
        return Phases.of(count).orElseThrow(() -> n.fail("must be 1 or 3, was " + count));
    }

    private static AccessoryPhases accessoryPhases(JsonNodes n) {
        return phases(n) == Phases.THREE ? AccessoryPhases.THREE : AccessoryPhases.ONE;
    }

    private static Element element(JsonNodes n) {
        String kind = n.field("kind").string();
        String id = n.field("id").string();
        int offset = n.field("offsetModules").integer();
        int width = n.field("widthModules").integer();
        String label = n.field("label").string();
        String marking = n.field("marking").string();
        boolean swapped = n.field("sidesSwapped").bool();
        return switch (kind) {
            case "device" -> new Device(id, offset, width, label, marking, swapped,
                    n.field("style").code(DeviceStyle.class),
                    n.field("on").bool(),
                    n.field("poles").objects(p -> new Pole(p.field("transit").bool())));
            case "ats" -> new Ats(id, offset, width, label, marking, swapped,
                    n.field("state").code(AtsState.class),
                    phases(n.field("phases")));
            case "accessory" -> {
                JsonNodes phases = n.field("phases");
                yield new Accessory(id, offset, width, label, marking, swapped,
                        n.field("accessoryType").code(AccessoryType.class),
                        phases.isNull() ? AccessoryPhases.NONE : accessoryPhases(phases));
            }
            default -> throw n.field("kind").fail("unknown element kind \"" + kind + "\"");
        };
    }

    private static Wire wire(JsonNodes n) {
        return new Wire(
                n.field("id").string(),
                n.field("colour").code(WireColour.class),
                n.field("crossSection").code(CrossSection.class),
                n.field("start").object(PanelReader::endpoint),
                n.field("end").object(PanelReader::endpoint),
                n.field("bends").objects(b -> new Bend(b.field("x").integer(), b.field("y").integer())));
    }

    private static Endpoint endpoint(JsonNodes n) {
        String kind = n.field("kind").string();
        return switch (kind) {
            case "pole" -> new Endpoint.PoleTerminal(
                    n.field("elementId").string(),
                    n.field("poleIndex").integer(),
                    n.field("side").code(PoleSide.class));
            case "terminal" -> new Endpoint.BlockTerminal(
                    n.field("terminalBlockId").string(),
                    n.field("terminalIndex").integer(),
                    n.field("contactSide").code(ContactSide.class));
            case "cableWire" -> new Endpoint.CableWireRef(n.field("cableWireId").string());
            case "busbar" -> new Endpoint.BusbarFeed(
                    n.field("busbarId").string(),
                    n.field("feedIndex").integer());
            default -> throw n.field("kind").fail("unknown endpoint kind \"" + kind + "\"");
        };
    }
}
