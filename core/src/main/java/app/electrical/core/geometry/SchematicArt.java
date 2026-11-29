package app.electrical.core.geometry;

import static app.electrical.core.geometry.Geometry.MODULE;
import static app.electrical.core.geometry.Geometry.ROW_BLOCK_H;

import app.electrical.core.geometry.Primitive.Anchor;
import app.electrical.core.model.Accessory;
import app.electrical.core.model.Ats;
import app.electrical.core.model.Device;
import app.electrical.core.model.Element;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Builds the read-only {@link Drawing} of a panel: layout plus every shape, in the web editor's layer order. */
public final class SchematicArt {

    /** Halo width beyond the wire width: 2 mm (panel-domain "Styles"). */
    private static final double HALO_EXTRA = 20;
    private static final double HALO_OPACITY = 0.5;

    private SchematicArt() {
    }

    /**
     * @param shortCircuitWireIds wires to mark with the short-circuit halo (ids that match no wire are ignored)
     */
    public static Drawing of(PanelContent content, Captions captions, Set<String> shortCircuitWireIds) {
        Layout layout = PanelLayout.compute(content);
        List<Part> parts = new ArrayList<>();
        parts.add(new Part(Part.Kind.SHEET, "", List.of(Art.rect(0, 0, layout.width(), layout.height(), 0, Styles.SHEET))));
        for (RailBox rail : layout.rails()) {
            parts.add(rail(rail));
        }
        for (Row row : Row.values()) {
            int y = row == Row.TOP ? layout.topRowY() : layout.bottomRowY();
            parts.add(new Part(Part.Kind.ROW_BAND, row.code(), List.of(
                    Art.rect(layout.railsLeft(), y, layout.railWidthModules() * MODULE, ROW_BLOCK_H, 0, Styles.ROW_BAND),
                    Art.text(layout.railsLeft() + 20, y - 20, captions.row(row), 36, 400, Anchor.START, Colours.MUTED))));
        }
        // wires lie under the bodies; contacts and feeds come above them
        for (Wire wire : content.wires()) {
            wire(layout, wire, shortCircuitWireIds.contains(wire.id())).ifPresent(parts::add);
        }
        for (CableBox box : layout.cableBoxes()) {
            parts.add(new Part(Part.Kind.CABLE_BOX, box.id(), CableArt.body(box, captions)));
        }
        for (Row row : Row.values()) {
            for (TerminalBlock block : content.row(row)) {
                parts.add(new Part(Part.Kind.ROW_BLOCK, block.id(), BlockArt.body(block, layout.blocks().get(block.id()))));
            }
        }
        for (Rail rail : content.rails()) {
            for (TerminalBlock block : rail.terminalBlocks()) {
                parts.add(new Part(Part.Kind.RAIL_BLOCK, block.id(), BlockArt.body(block, layout.blocks().get(block.id()))));
            }
            for (Element element : rail.elements()) {
                parts.add(new Part(Part.Kind.ELEMENT, element.id(),
                        element(element, layout.elements().get(element.id()), captions)));
            }
        }
        for (BusbarBox box : layout.busbars().values()) {
            parts.add(new Part(Part.Kind.BUSBAR, box.id(), BusbarArt.body(box)));
        }
        for (CableBox box : layout.cableBoxes()) {
            parts.add(new Part(Part.Kind.CABLE_CONTACTS, box.id(), CableArt.contacts(box)));
        }
        for (Row row : Row.values()) {
            for (TerminalBlock block : content.row(row)) {
                parts.add(new Part(Part.Kind.BLOCK_CONTACTS, block.id(),
                        BlockArt.contacts(block, layout.blocks().get(block.id()))));
            }
        }
        for (Rail rail : content.rails()) {
            for (TerminalBlock block : rail.terminalBlocks()) {
                parts.add(new Part(Part.Kind.BLOCK_CONTACTS, block.id(),
                        BlockArt.contacts(block, layout.blocks().get(block.id()))));
            }
            for (Element element : rail.elements()) {
                List<Primitive> dots = new ArrayList<>();
                for (Terminals.ElementTerminal terminal : Terminals.elementTerminals(layout.elements().get(element.id()))) {
                    dots.add(BlockArt.dot(terminal.x(), terminal.y()));
                }
                parts.add(new Part(Part.Kind.ELEMENT_CONTACTS, element.id(), dots));
            }
        }
        for (BusbarBox box : layout.busbars().values()) {
            parts.add(new Part(Part.Kind.BUSBAR_FEEDS, box.id(), BusbarArt.feeds(box)));
        }
        return new Drawing(layout, Terminals.viewBounds(layout, content.wires()), parts);
    }

    private static Part rail(RailBox rail) {
        List<Primitive> out = new ArrayList<>();
        out.add(Art.rect(rail.x(), rail.y(), rail.w(), rail.h(), 0, Styles.RAIL));
        out.add(new Primitive.Line(rail.x(), rail.cy() - 60, rail.x() + rail.w(), rail.cy() - 60, Styles.GROOVE));
        out.add(new Primitive.Line(rail.x(), rail.cy() + 60, rail.x() + rail.w(), rail.cy() + 60, Styles.GROOVE));
        out.add(Art.text(rail.x() - 20, rail.cy() + 14, String.valueOf(rail.index() + 1), 40, 400, Anchor.END,
                Colours.MUTED));
        return new Part(Part.Kind.RAIL, rail.id(), out);
    }

    private static List<Primitive> element(Element element, ElementBox box, Captions captions) {
        return switch (element) {
            case Device device -> DeviceArt.of(device, box);
            case Ats ats -> AtsArt.of(ats, box, captions);
            case Accessory accessory -> AccessoryArt.of(accessory, box);
        };
    }

    private static Optional<Part> wire(Layout layout, Wire wire, boolean shortCircuit) {
        return Terminals.wirePolyline(layout, wire).map(points -> {
            List<PathCommand> path = PathCommand.rounded(points);
            double width = Styles.wireWidth(wire.crossSection());
            List<Primitive> out = new ArrayList<>();
            if (shortCircuit) {
                out.add(new Primitive.Path(path, Style.line(Colours.SHORT_CIRCUIT_HALO, width + HALO_EXTRA)
                        .withStrokeOpacity(HALO_OPACITY).roundJoined()));
            }
            out.add(new Primitive.Path(path, Style.line(Colours.of(wire.colour()), width).roundJoined()));
            if (wire.colour() == WireColour.GREEN_YELLOW) {
                out.add(new Primitive.Path(path, Style.line(Colours.YELLOW, width).withDash(30, 30).roundJoined()));
            }
            return new Part(Part.Kind.WIRE, wire.id(), out);
        });
    }
}
