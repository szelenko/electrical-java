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

    static List<Primitive> body(Styles s, TerminalBlock block, BlockBox box) {
        List<Primitive> out = new ArrayList<>();
        out.add(rect(box.x(), box.y(), box.w(), box.h(), 8, s.blockBody(Colours.itemFill(block.colour()))));
        if (block.colour() == ItemColour.GREEN_YELLOW) {
            out.add(Styles.stripes(box.x(), box.y(), box.w(), box.h(), Styles.STRIPES_INSET));
        }
        if (box.onRail()) {
            double cx = box.x() + Geometry.MODULE / 2.0;
            // a block without contacts (invalid, but it must open) has no bar and no ticks
            if (block.terminalCount() > 0) {
                int first = Terminals.railContactY(box, 0);
                int last = Terminals.railContactY(box, block.terminalCount() - 1);
                out.add(new Primitive.Line(cx, first, cx, last, s.blockBar));
            }
            for (int i = 0; i < block.terminalCount(); i++) {
                int y = Terminals.railContactY(box, i);
                out.add(new Primitive.Line(box.x() + Geometry.VBLOCK_INSET, y,
                        box.x() + Geometry.MODULE - Geometry.VBLOCK_INSET, y, s.blockBar));
            }
            if (!block.label().isEmpty()) {
                out.add(Art.text(cx + 22, box.y() + box.h() - 40, block.label(), 36, 400, Anchor.START, s.palette().caption())
                        .rotated(-90).halo(s.palette().sheet(), 6));
            }
        } else {
            double midY = box.y() + box.h() / 2.0;
            if (block.terminalCount() > 0) {
                int first = rowX(box, block, 0);
                int last = rowX(box, block, block.terminalCount() - 1);
                out.add(new Primitive.Line(first, midY, last, midY, s.blockBar));
            }
            for (int i = 0; i < block.terminalCount(); i++) {
                int x = rowX(box, block, i);
                out.add(new Primitive.Line(x, box.y(), x, box.y() + box.h(), s.blockBar));
            }
            if (!block.label().isEmpty()) {
                out.add(Art.text(box.x() + box.w() / 2.0, midY + 14, block.label(), 40, 400, Anchor.MIDDLE,
                        s.palette().caption()).halo(s.palette().sheet(), 6));
            }
        }
        return out;
    }

    private static int rowX(BlockBox box, TerminalBlock block, int i) {
        return Geometry.terminalX(box.x(), block.widthModules(), i, block.terminalCount());
    }

    /** The contact dots of a block: both sides of every contact. */
    static List<Primitive> contacts(Styles s, TerminalBlock block, BlockBox box) {
        List<Primitive> out = new ArrayList<>();
        for (int i = 0; i < block.terminalCount(); i++) {
            if (box.onRail()) {
                int y = Terminals.railContactY(box, i);
                out.add(dot(s, box.x() + Geometry.VBLOCK_INSET, y));
                out.add(dot(s, box.x() + Geometry.MODULE - Geometry.VBLOCK_INSET, y));
            } else {
                int x = rowX(box, block, i);
                out.add(dot(s, x, box.y()));
                out.add(dot(s, x, box.y() + box.h()));
            }
        }
        return out;
    }

    static Primitive dot(Styles s, double x, double y) {
        return new Primitive.Circle(x, y, 18, s.terminal);
    }

}
