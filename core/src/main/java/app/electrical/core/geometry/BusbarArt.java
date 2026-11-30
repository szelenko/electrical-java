package app.electrical.core.geometry;

import static app.electrical.core.geometry.Art.rect;

import app.electrical.core.geometry.Primitive.Anchor;
import app.electrical.core.model.ItemColour;
import java.util.ArrayList;
import java.util.List;

/** A busbar: a thin bar against the input edge of the covered devices, phase texts and the feed points. */
final class BusbarArt {

    private BusbarArt() {
    }

    static List<Primitive> body(Styles s, BusbarBox box) {
        List<Primitive> out = new ArrayList<>();
        out.add(rect(box.x(), box.y(), box.w(), box.h(), 10, Styles.busbar(Colours.itemFill(box.colour()))));
        if (box.colour() == ItemColour.GREEN_YELLOW) {
            out.add(Styles.stripes(box.x(), box.y(), box.w(), box.h(), Styles.STRIPES_INSET_BUSBAR));
        }
        for (BusbarBox.PoleLabel label : box.poleLabels()) {
            out.add(phaseLabel(s, label.x(), box.y() + box.h() / 2.0, label.text(), Anchor.MIDDLE));
        }
        return out;
    }

    /** The feed points and, on a three-phase busbar, the phase texts next to them. */
    static List<Primitive> feeds(Styles s, BusbarBox box) {
        List<Primitive> out = new ArrayList<>();
        for (var feed : box.feeds().entrySet()) {
            Pt pt = feed.getValue();
            out.add(new Primitive.Circle(pt.x(), pt.y(), 18,
                    Style.box(Colours.feed(feed.getKey()), s.palette().sheet(), 6)));
        }
        if (box.type().rotates()) {
            for (var feed : box.feeds().entrySet()) {
                Pt pt = feed.getValue();
                out.add(phaseLabel(s, pt.x() + 22, pt.y() + (box.dir() == Direction.UP ? -34 : 34),
                        labelOf(feed.getKey()), Anchor.START));
            }
        }
        return out;
    }

    private static String labelOf(int role) {
        return BusbarCover.feedLabel(role);
    }

    private static Primitive phaseLabel(Styles s, double x, double y, String text, Anchor anchor) {
        return Art.text(x, y, text, 22, 600, anchor, s.palette().caption()).centredVertically().halo(s.palette().sheet(), 5);
    }
}
