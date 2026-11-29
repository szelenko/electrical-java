package app.electrical.core.format;

import app.electrical.core.model.Accessory;
import app.electrical.core.model.Ats;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.Device;
import app.electrical.core.model.Element;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.PanelMetadata;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.model.Phases;
import app.electrical.core.model.Pole;
import app.electrical.core.model.Rail;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import java.util.function.BiConsumer;

/** Maps the model to the JSON tree of a panel file (format version 1). */
final class PanelWriter {

    private static final JsonNodeFactory F = JsonNodeFactory.instance;

    private PanelWriter() {
    }

    static ObjectNode panel(int formatVersion, StoredPanel stored) {
        PanelContent c = stored.panel().content();
        PanelMetadata meta = stored.metadata();
        ObjectNode root = F.objectNode();
        root.put("formatVersion", formatVersion);
        root.put("id", stored.panel().id());
        root.put("name", stored.panel().name());
        root.put("createdAt", meta.createdAt().toString());
        root.put("updatedAt", meta.updatedAt().toString());
        meta.trashedAt().ifPresent(at -> root.put("trashedAt", at.toString()));
        ObjectNode content = root.putObject("content");
        content.put("railWidthModules", c.railWidthModules());
        content.put("inputCableSide", c.inputCableSide().code());
        content.put("outputCableSide", c.outputCableSide().code());
        content.set("inputCables", array(c.inputCables(), PanelWriter::inputCable));
        content.set("outputCables", array(c.outputCables(), PanelWriter::outputCable));
        content.set("terminalRow", array(c.terminalRow(), PanelWriter::terminalBlock));
        content.set("bottomTerminalRow", array(c.bottomTerminalRow(), PanelWriter::terminalBlock));
        content.set("rails", array(c.rails(), PanelWriter::rail));
        content.set("wires", array(c.wires(), PanelWriter::wire));
        return root;
    }

    private static <T> ArrayNode array(List<T> items, BiConsumer<ObjectNode, T> writer) {
        ArrayNode array = F.arrayNode();
        for (T item : items) {
            writer.accept(array.addObject(), item);
        }
        return array;
    }

    private static void cableWire(ObjectNode n, CableWire w) {
        n.put("id", w.id());
        n.put("colour", w.colour().code());
    }

    private static void inputCable(ObjectNode n, InputCable c) {
        n.put("id", c.id());
        n.put("label", c.label());
        n.put("voltageTenths", c.voltageTenths());
        n.put("frequencyHundredths", c.frequencyHundredths());
        n.put("crossSectionHundredths", c.crossSectionHundredths());
        n.set("wires", array(c.wires(), PanelWriter::cableWire));
    }

    private static void outputCable(ObjectNode n, OutputCable c) {
        n.put("id", c.id());
        n.put("label", c.label());
        n.put("description", c.description());
        n.put("load", c.load().code());
        n.set("wires", array(c.wires(), PanelWriter::cableWire));
    }

    private static void colour(ObjectNode n, ItemColour colour) {
        JsonNode value = colour.wireColour().<JsonNode>map(w -> F.textNode(w.code())).orElse(F.nullNode());
        n.set("colour", value);
    }

    private static void terminalBlock(ObjectNode n, TerminalBlock b) {
        n.put("id", b.id());
        n.put("offsetModules", b.offsetModules());
        n.put("widthModules", b.widthModules());
        n.put("terminalCount", b.terminalCount());
        colour(n, b.colour());
        n.put("label", b.label());
    }

    private static void rail(ObjectNode n, Rail r) {
        n.put("id", r.id());
        n.put("spacingTenths", r.spacingTenths());
        n.set("elements", array(r.elements(), PanelWriter::element));
        n.set("terminalBlocks", array(r.terminalBlocks(), PanelWriter::terminalBlock));
        n.set("busbars", array(r.busbars(), PanelWriter::busbar));
    }

    private static void busbar(ObjectNode n, Busbar b) {
        n.put("id", b.id());
        n.put("type", b.type().code());
        colour(n, b.colour());
        n.put("firstElementId", b.firstElementId());
        n.put("count", b.count());
    }

    private static void element(ObjectNode n, Element e) {
        n.put("kind", switch (e) {
            case Device d -> "device";
            case Ats a -> "ats";
            case Accessory a -> "accessory";
        });
        n.put("id", e.id());
        n.put("offsetModules", e.offsetModules());
        n.put("widthModules", e.widthModules());
        n.put("label", e.label());
        n.put("marking", e.marking());
        n.put("sidesSwapped", e.sidesSwapped());
        switch (e) {
            case Device d -> {
                n.put("style", d.style().code());
                n.put("on", d.on());
                ArrayNode poles = n.putArray("poles");
                for (Pole pole : d.poles()) {
                    poles.addObject().put("transit", pole.transit());
                }
            }
            case Ats a -> {
                n.put("state", a.state().code());
                n.put("phases", a.phases().count());
            }
            case Accessory a -> {
                n.put("accessoryType", a.type().code());
                switch (a.phases()) {
                    case NONE -> n.putNull("phases");
                    case ONE -> n.put("phases", Phases.ONE.count());
                    case THREE -> n.put("phases", Phases.THREE.count());
                }
            }
        }
    }

    private static void wire(ObjectNode n, Wire w) {
        n.put("id", w.id());
        n.put("colour", w.colour().code());
        n.put("crossSection", w.crossSection().code());
        endpoint(n.putObject("start"), w.start());
        endpoint(n.putObject("end"), w.end());
        ArrayNode bends = n.putArray("bends");
        w.bends().forEach(b -> bends.addObject().put("x", b.x()).put("y", b.y()));
    }

    private static void endpoint(ObjectNode n, Endpoint e) {
        switch (e) {
            case Endpoint.PoleTerminal p -> {
                n.put("kind", "pole");
                n.put("elementId", p.elementId());
                n.put("poleIndex", p.poleIndex());
                n.put("side", p.side().code());
            }
            case Endpoint.BlockTerminal t -> {
                n.put("kind", "terminal");
                n.put("terminalBlockId", t.terminalBlockId());
                n.put("terminalIndex", t.terminalIndex());
                n.put("contactSide", t.contactSide().code());
            }
            case Endpoint.CableWireRef c -> {
                n.put("kind", "cableWire");
                n.put("cableWireId", c.cableWireId());
            }
            case Endpoint.BusbarFeed b -> {
                n.put("kind", "busbar");
                n.put("busbarId", b.busbarId());
                n.put("feedIndex", b.feedIndex());
            }
        }
    }

}
