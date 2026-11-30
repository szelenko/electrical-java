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
    /** Casing width beyond the wire (tenths of a mm). */
    public static final double CASING_EXTRA = 6;

    private SchematicArt() {
    }

    /**
     * @param shortCircuitWireIds wires to mark with the short-circuit halo (ids that match no wire are ignored)
     * @param palette             the themed chrome colours ({@link SchematicPalette#LIGHT} for the PDF)
     */
    public static Drawing of(PanelContent content, Captions captions, Set<String> shortCircuitWireIds,
                             SchematicPalette palette) {
        return of(content, captions, shortCircuitWireIds, Set.of(), palette);
    }

    /**
     * As {@link #of(PanelContent, Captions, Set, SchematicPalette)}, and every wire in {@code energisedWireIds} gets
     * the palette's casing under it (print: the PDF; the editor draws its casing as a live overlay and passes none).
     */
    public static Drawing of(PanelContent content, Captions captions, Set<String> shortCircuitWireIds,
                             Set<String> energisedWireIds, SchematicPalette palette) {
        Styles s = Styles.of(palette);
        Layout layout = PanelLayout.compute(content);
        List<Part> parts = new ArrayList<>();
        parts.add(new Part(Part.Kind.SHEET, "", List.of(Art.rect(0, 0, layout.width(), layout.height(), 0, s.sheet))));
        for (RailBox rail : layout.rails()) {
            parts.add(rail(s, rail));
        }
        for (Row row : Row.values()) {
            int y = row == Row.TOP ? layout.topRowY() : layout.bottomRowY();
            parts.add(new Part(Part.Kind.ROW_BAND, row.code(), List.of(
                    Art.rect(layout.railsLeft(), y, layout.railWidthModules() * MODULE, ROW_BLOCK_H, 0, s.rowBand),
                    Art.text(layout.railsLeft() + 20, y - 20, captions.row(row), 36, 400, Anchor.START, s.palette().muted()))));
        }
        // wires lie under the bodies; contacts and feeds come above them
        for (Wire wire : content.wires()) {
            wirePart(layout, wire, shortCircuitWireIds.contains(wire.id()), palette, energisedWireIds.contains(wire.id()))
                    .ifPresent(parts::add);
        }
        for (CableBox box : layout.cableBoxes()) {
            parts.add(new Part(Part.Kind.CABLE_BOX, box.id(), CableArt.body(s, box, captions)));
        }
        for (Row row : Row.values()) {
            for (TerminalBlock block : content.row(row)) {
                parts.add(new Part(Part.Kind.ROW_BLOCK, block.id(), BlockArt.body(s, block, layout.blocks().get(block.id()))));
            }
        }
        for (Rail rail : content.rails()) {
            for (TerminalBlock block : rail.terminalBlocks()) {
                parts.add(new Part(Part.Kind.RAIL_BLOCK, block.id(), BlockArt.body(s, block, layout.blocks().get(block.id()))));
            }
            for (Element element : rail.elements()) {
                parts.add(new Part(Part.Kind.ELEMENT, element.id(),
                        element(s, element, layout.elements().get(element.id()), captions)));
            }
        }
        for (BusbarBox box : layout.busbars().values()) {
            parts.add(new Part(Part.Kind.BUSBAR, box.id(), BusbarArt.body(s, box)));
        }
        for (CableBox box : layout.cableBoxes()) {
            parts.add(new Part(Part.Kind.CABLE_CONTACTS, box.id(), CableArt.contacts(s, box)));
        }
        for (Row row : Row.values()) {
            for (TerminalBlock block : content.row(row)) {
                parts.add(new Part(Part.Kind.BLOCK_CONTACTS, block.id(),
                        BlockArt.contacts(s, block, layout.blocks().get(block.id()))));
            }
        }
        for (Rail rail : content.rails()) {
            for (TerminalBlock block : rail.terminalBlocks()) {
                parts.add(new Part(Part.Kind.BLOCK_CONTACTS, block.id(),
                        BlockArt.contacts(s, block, layout.blocks().get(block.id()))));
            }
            for (Element element : rail.elements()) {
                List<Primitive> dots = new ArrayList<>();
                for (Terminals.ElementTerminal terminal : Terminals.elementTerminals(layout.elements().get(element.id()))) {
                    dots.add(BlockArt.dot(s, terminal.x(), terminal.y()));
                }
                parts.add(new Part(Part.Kind.ELEMENT_CONTACTS, element.id(), dots));
            }
        }
        for (BusbarBox box : layout.busbars().values()) {
            parts.add(new Part(Part.Kind.BUSBAR_FEEDS, box.id(), BusbarArt.feeds(s, box)));
        }
        return new Drawing(layout, Terminals.viewBounds(layout, content.wires()), parts);
    }

    private static Part rail(Styles s, RailBox rail) {
        List<Primitive> out = new ArrayList<>();
        out.add(Art.rect(rail.x(), rail.y(), rail.w(), rail.h(), 0, s.rail));
        out.add(new Primitive.Line(rail.x(), rail.cy() - 60, rail.x() + rail.w(), rail.cy() - 60, s.groove));
        out.add(new Primitive.Line(rail.x(), rail.cy() + 60, rail.x() + rail.w(), rail.cy() + 60, s.groove));
        out.add(Art.text(rail.x() - 20, rail.cy() + 14, String.valueOf(rail.index() + 1), 40, 400, Anchor.END,
                s.palette().muted()));
        return new Part(Part.Kind.RAIL, rail.id(), out);
    }

    private static List<Primitive> element(Styles s, Element element, ElementBox box, Captions captions) {
        return switch (element) {
            case Device device -> DeviceArt.of(s, device, box);
            case Ats ats -> AtsArt.of(s, ats, box, captions);
            case Accessory accessory -> AccessoryArt.of(s, accessory, box);
        };
    }

    /** The part of one wire in a layout (the same shapes as in {@link #of}); empty when an endpoint does not exist. */
    public static Optional<Part> wirePart(Layout layout, Wire wire, boolean shortCircuit) {
        return wirePart(layout, wire, shortCircuit, SchematicPalette.LIGHT, false);
    }

    /** As above; an energised wire gets the palette's casing (full opacity) between its halo and colour. */
    private static Optional<Part> wirePart(Layout layout, Wire wire, boolean shortCircuit, SchematicPalette palette,
                                           boolean energised) {
        return Terminals.wirePolyline(layout, wire).map(points -> {
            List<PathCommand> path = PathCommand.rounded(points);
            double width = Styles.wireWidth(wire.crossSection());
            List<Primitive> out = new ArrayList<>();
            if (shortCircuit) {
                out.add(new Primitive.Path(path, Style.line(Colours.SHORT_CIRCUIT_HALO, width + HALO_EXTRA)
                        .withStrokeOpacity(HALO_OPACITY).roundJoined()));
            }
            if (energised) {
                out.add(new Primitive.Path(path, Style.line(palette.casing(), width + CASING_EXTRA).roundJoined()));
            }
            out.add(new Primitive.Path(path, Style.line(Colours.of(wire.colour()), width).roundJoined()));
            if (wire.colour() == WireColour.GREEN_YELLOW) {
                out.add(new Primitive.Path(path, Style.line(Colours.YELLOW, width).withDash(30, 30).roundJoined()));
            }
            return new Part(Part.Kind.WIRE, wire.id(), out);
        });
    }
}
