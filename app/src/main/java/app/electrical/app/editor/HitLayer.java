package app.electrical.app.editor;

import app.electrical.app.i18n.Messages;
import app.electrical.core.editor.ItemRef;
import app.electrical.core.geometry.BlockBox;
import app.electrical.core.geometry.BusbarBox;
import app.electrical.core.geometry.CableBox;
import app.electrical.core.geometry.CableKind;
import app.electrical.core.geometry.ElementBox;
import app.electrical.core.geometry.Layout;
import app.electrical.core.geometry.Pt;
import app.electrical.core.geometry.RailBox;
import app.electrical.core.geometry.Styles;
import app.electrical.core.geometry.Terminals;
import app.electrical.core.model.Accessory;
import app.electrical.core.model.Ats;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.ContactSide;
import app.electrical.core.model.Device;
import app.electrical.core.model.Element;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Rail;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import app.electrical.core.summary.Describer;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;
import javafx.scene.shape.StrokeLineJoin;

/**
 * The invisible hit nodes of a drawing, in the order a click reaches them: the sheet, rails, wires (below the bodies, or
 * above them in translucent mode), bodies, toggle zones, contacts and busbar feeds. Each node carries a {@link Target}.
 */
final class HitLayer {

    private static final Color CLEAR = Color.TRANSPARENT;
    private static final double MIN_WIRE_HIT = 50;
    private static final double CABLE_HIT_R = 25;
    private static final double RAIL_BLOCK_HIT_R = 30;
    private static final double ROW_BLOCK_HIT_R = 38;
    private static final double DEVICE_HIT_R = 38;
    private static final double ATS_HIT_R = 34;

    private HitLayer() {
    }

    static List<Node> build(Layout layout, PanelContent content, Messages m, boolean translucent,
                            java.util.Map<String, String> cableTitles) {
        List<Node> nodes = new ArrayList<>();
        nodes.add(box(0, 0, layout.width(), layout.height(), new Target.Background()));
        for (RailBox rail : layout.rails()) {
            nodes.add(box(rail.x(), rail.y(), rail.w(), rail.h(), new Target.Item(
                    new ItemRef(ItemRef.Kind.RAIL, rail.id()), m.get("editor.shape.rail", "n", rail.index() + 1))));
        }
        List<Node> wires = wires(layout, content);
        if (!translucent) {
            nodes.addAll(wires);
        }
        for (CableBox box : layout.cableBoxes()) {
            ItemRef.Kind kind = box.kind() == CableKind.INPUT ? ItemRef.Kind.INPUT_CABLE : ItemRef.Kind.OUTPUT_CABLE;
            nodes.add(box(box.x(), box.y(), box.w(), box.h(),
                    new Target.Item(new ItemRef(kind, box.id()), cableTitles.getOrDefault(box.id(), ""))));
        }
        for (Row row : Row.values()) {
            for (TerminalBlock block : content.row(row)) {
                bodyOfBlock(nodes, layout, block, m);
            }
        }
        for (Rail rail : content.rails()) {
            for (TerminalBlock block : rail.terminalBlocks()) {
                bodyOfBlock(nodes, layout, block, m);
            }
            for (Element element : rail.elements()) {
                ElementBox box = layout.elements().get(element.id());
                if (box != null) {
                    nodes.add(box(box.x(), box.y(), box.w(), box.h(),
                            new Target.Item(new ItemRef(ItemRef.Kind.ELEMENT, element.id()), "")));
                }
            }
        }
        for (Rail rail : content.rails()) {
            for (Busbar busbar : rail.busbars()) {
                BusbarBox box = layout.busbars().get(busbar.id());
                if (box != null) {
                    nodes.add(box(box.x(), box.y(), box.w(), box.h(), new Target.Item(
                            new ItemRef(ItemRef.Kind.BUSBAR, busbar.id()), m.get("editor.shape.busbar",
                                    "type", Describer.busbarTypeName(busbar.type()), "count", busbar.count()))));
                }
            }
        }
        if (translucent) {
            nodes.addAll(wires);
        }
        // toggle zones, then contacts
        for (Rail rail : content.rails()) {
            for (Element element : rail.elements()) {
                ElementBox box = layout.elements().get(element.id());
                if (box == null) {
                    continue;
                }
                ToggleZones.of(element, box, m).ifPresent(zone -> {
                    Rectangle r = new Rectangle(zone.x(), zone.y(), zone.w(), zone.h());
                    r.setArcWidth(16);
                    r.setArcHeight(16);
                    nodes.add(hit(r, new Target.Toggle(element.id(), zone.x(), zone.y(), zone.w(), zone.h(),
                            zone.label())));
                });
            }
        }
        for (CableBox box : layout.cableBoxes()) {
            for (CableBox.WirePoint wire : box.wires()) {
                nodes.add(circle(wire.pt(), CABLE_HIT_R, new Target.Terminal(new Endpoint.CableWireRef(wire.id()),
                        wire.pt(), CABLE_HIT_R, "")));
            }
        }
        for (Row row : Row.values()) {
            for (TerminalBlock block : content.row(row)) {
                blockContacts(nodes, layout, block, m);
            }
        }
        for (Rail rail : content.rails()) {
            for (TerminalBlock block : rail.terminalBlocks()) {
                blockContacts(nodes, layout, block, m);
            }
            for (Element element : rail.elements()) {
                elementContacts(nodes, layout, element, m);
            }
            for (Busbar busbar : rail.busbars()) {
                BusbarBox box = layout.busbars().get(busbar.id());
                if (box == null) {
                    continue;
                }
                double r = busbar.type().rotates() ? 24 : 26;
                box.feeds().forEach((role, pt) -> nodes.add(circle(pt, r, new Target.Terminal(
                        new Endpoint.BusbarFeed(busbar.id(), role), pt, r, m.get("editor.shape.busbarFeed",
                                "feed", Describer.feedRoleName(busbar.type(), role))))));
            }
        }
        return nodes;
    }

    private static void bodyOfBlock(List<Node> nodes, Layout layout, TerminalBlock block, Messages m) {
        BlockBox box = layout.blocks().get(block.id());
        if (box == null) {
            return;
        }
        nodes.add(box(box.x(), box.y(), box.w(), box.h(),
                new Target.Item(new ItemRef(ItemRef.Kind.BLOCK, block.id()), blockTitle(box, block, m))));
    }

    private static String blockTitle(BlockBox box, TerminalBlock block, Messages m) {
        String colour = block.colour().wireColour().map(c -> m.get("domain.colour." + c.code()))
                .orElseGet(() -> m.get("domain.colour.default"));
        String prefix = box.onRail() ? "editor.shape.railBlock" : "editor.shape.rowBlock";
        if (block.label().isEmpty()) {
            return m.get(prefix, "count", block.terminalCount(), "colour", colour);
        }
        return m.get(prefix + "Labelled", "label", block.label(), "count", block.terminalCount(), "colour", colour);
    }

    private static List<Node> wires(Layout layout, PanelContent content) {
        List<Node> out = new ArrayList<>();
        for (Wire wire : content.wires()) {
            Terminals.wirePolyline(layout, wire).ifPresent(points -> {
                Path path = new Path();
                path.getElements().add(new MoveTo(points.get(0).x(), points.get(0).y()));
                for (Pt p : points.subList(1, points.size())) {
                    path.getElements().add(new LineTo(p.x(), p.y()));
                }
                path.setFill(null);
                path.setStroke(CLEAR);
                path.setStrokeWidth(Math.max(Styles.wireWidth(wire.crossSection()), MIN_WIRE_HIT));
                path.setStrokeLineJoin(StrokeLineJoin.ROUND);
                out.add(hit(path, new Target.Item(new ItemRef(ItemRef.Kind.WIRE, wire.id()), "")));
            });
        }
        return out;
    }

    private static void blockContacts(List<Node> nodes, Layout layout, TerminalBlock block, Messages m) {
        BlockBox box = layout.blocks().get(block.id());
        if (box == null) {
            return;
        }
        for (int i = 0; i < block.terminalCount(); i++) {
            int index = i;
            for (ContactSide side : box.onRail() ? new ContactSide[] {ContactSide.LEFT, ContactSide.RIGHT}
                    : new ContactSide[] {ContactSide.TOP, ContactSide.BOTTOM}) {
                Endpoint endpoint = new Endpoint.BlockTerminal(block.id(), i, side);
                Terminals.endpointPoint(layout, endpoint).ifPresent(pt -> {
                    double r = box.onRail() ? RAIL_BLOCK_HIT_R : ROW_BLOCK_HIT_R;
                    nodes.add(circle(pt, r, new Target.Terminal(endpoint, pt, r,
                            m.get("editor.contact.terminal", "n", index + 1))));
                });
            }
        }
    }

    private static void elementContacts(List<Node> nodes, Layout layout, Element element, Messages m) {
        ElementBox box = layout.elements().get(element.id());
        if (box == null) {
            return;
        }
        for (Terminals.ElementTerminal terminal : Terminals.elementTerminals(box)) {
            double r = Math.min(element instanceof Ats ? ATS_HIT_R : DEVICE_HIT_R,
                    Math.floor(box.w() / (double) terminal.slots() / 2));
            Pt pt = new Pt(terminal.x(), terminal.y());
            Endpoint endpoint = new Endpoint.PoleTerminal(element.id(), terminal.index(), terminal.side());
            nodes.add(circle(pt, r, new Target.Terminal(endpoint, pt, r, terminalTitle(element, terminal, m))));
        }
    }

    private static String terminalTitle(Element element, Terminals.ElementTerminal t, Messages m) {
        if (t.side() == PoleSide.COIL) {
            return m.get("editor.contact.coil", "name", t.index() == 0 ? "A1" : "A2");
        }
        String side = m.get("domain.side." + t.side().code());
        return switch (element) {
            case Ats ats -> {
                if (t.side() == PoleSide.INPUT) {
                    String[] name = Describer.atsInputName(t.index(), ats.phases());
                    yield m.get("editor.contact.atsInput", "name",
                            m.get(name[0].equals("A") ? "domain.ats.sourceA" : "domain.ats.sourceB") + " " + name[1]);
                }
                yield m.get("editor.contact.atsOutput", "name", Describer.atsOutputName(t.index(), ats.phases()));
            }
            case Accessory accessory -> m.get("editor.contact.accessory",
                    "role", Describer.accessoryRole(t.index(), accessory.phases()), "side", side);
            case Device device -> m.get("editor.contact.pole", "n", t.index() + 1, "side", side);
        };
    }

    // ---- node helpers ----

    private static Node box(double x, double y, double w, double h, Target target) {
        return hit(new Rectangle(x, y, w, h), target);
    }

    private static Node circle(Pt at, double r, Target target) {
        return hit(new Circle(at.x(), at.y(), r), target);
    }

    private static Node hit(Shape shape, Target target) {
        if (!(shape instanceof Path)) {
            shape.setFill(CLEAR);
        }
        shape.setUserData(target);
        return shape;
    }
}
