package app.electrical.core.geometry;

import static app.electrical.core.geometry.Art.rect;

import app.electrical.core.geometry.Primitive.Anchor;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.TerminalBlock;
import java.util.ArrayList;
import java.util.List;

/** Terminal blocks: a bar of joined contacts, in a terminal row (horizontal) or on a rail (vertical). */
final class BlockArt {

    private BlockArt() {
    }

    static List<Primitive> body(TerminalBlock block, BlockBox box) {
        List<Primitive> out = new ArrayList<>();
        out.add(rect(box.x(), box.y(), box.w(), box.h(), 8, Styles.blockBody(Colours.itemFill(block.colour()))));
        if (block.colour() == ItemColour.GREEN_YELLOW) {
            out.add(rect(box.x(), box.y(), box.w(), box.h(), 8, Styles.STRIPES));
        }
        if (box.onRail()) {
            double cx = box.x() + Geometry.MODULE / 2.0;
            // a block without contacts (invalid, but it must open) has no bar and no ticks
            if (block.terminalCount() > 0) {
                int first = Terminals.railContactY(box, 0);
                int last = Terminals.railContactY(box, block.terminalCount() - 1);
                out.add(new Primitive.Line(cx, first, cx, last, Styles.BLOCK_BAR));
            }
            for (int i = 0; i < block.terminalCount(); i++) {
                int y = Terminals.railContactY(box, i);
                out.add(new Primitive.Line(box.x() + Geometry.VBLOCK_INSET, y,
                        box.x() + Geometry.MODULE - Geometry.VBLOCK_INSET, y, Styles.BLOCK_BAR));
            }
            if (!block.label().isEmpty()) {
                out.add(Art.text(cx + 22, box.y() + box.h() - 40, block.label(), 36, 400, Anchor.START, Colours.CAPTION)
                        .rotated(-90).halo(Colours.SHEET, 6));
            }
        } else {
            double midY = box.y() + box.h() / 2.0;
            if (block.terminalCount() > 0) {
                int first = rowX(box, block, 0);
                int last = rowX(box, block, block.terminalCount() - 1);
                out.add(new Primitive.Line(first, midY, last, midY, Styles.BLOCK_BAR));
            }
            for (int i = 0; i < block.terminalCount(); i++) {
                int x = rowX(box, block, i);
                out.add(new Primitive.Line(x, box.y(), x, box.y() + box.h(), Styles.BLOCK_BAR));
            }
            if (!block.label().isEmpty()) {
                out.add(Art.text(box.x() + box.w() / 2.0, midY + 14, block.label(), 40, 400, Anchor.MIDDLE,
                        Colours.CAPTION).halo(Colours.SHEET, 6));
            }
        }
        return out;
    }

    private static int rowX(BlockBox box, TerminalBlock block, int i) {
        return Geometry.terminalX(box.x(), block.widthModules(), i, block.terminalCount());
    }

    /** The contact dots of a block: both sides of every contact. */
    static List<Primitive> contacts(TerminalBlock block, BlockBox box) {
        List<Primitive> out = new ArrayList<>();
        for (int i = 0; i < block.terminalCount(); i++) {
            if (box.onRail()) {
                int y = Terminals.railContactY(box, i);
                out.add(dot(box.x() + Geometry.VBLOCK_INSET, y));
                out.add(dot(box.x() + Geometry.MODULE - Geometry.VBLOCK_INSET, y));
            } else {
                int x = rowX(box, block, i);
                out.add(dot(x, box.y()));
                out.add(dot(x, box.y() + box.h()));
            }
        }
        return out;
    }

    static Primitive dot(double x, double y) {
        return new Primitive.Circle(x, y, 18, Styles.TERMINAL);
    }

}
