package app.electrical.core.geometry;

import static app.electrical.core.geometry.Art.rect;

import app.electrical.core.geometry.Primitive.Anchor;
import app.electrical.core.model.WireColour;
import java.util.ArrayList;
import java.util.List;

/** Cable boxes: body (box, icon, caption, label) and the wire points. */
final class CableArt {

    private CableArt() {
    }

    static String caption(CableBox box, Captions captions) {
        return box.kind() == CableKind.INPUT ? captions.inputCable().apply(box.index() + 1)
                : captions.outputCable().apply(box.index() + 1);
    }

    static List<Primitive> body(Styles s, CableBox box, Captions captions) {
        List<Primitive> out = new ArrayList<>();
        CableBoxContent.Content content = CableBoxContent.of(box);
        out.add(rect(box.x(), box.y(), box.w(), box.h(), 12, s.cableBox(box.kind())));
        out.add(new Primitive.Icon(box.icon().path(), content.icon().x(), content.icon().y(), Geometry.CABLE_ICON,
                content.rotated() ? -90 : 0, s.cableBoxColour(box.kind())));
        CableBoxContent.Fitted caption = CableBoxContent.fit(caption(box, captions), content.room());
        out.add(text(s, content.caption(), caption, content.rotated()));
        if (!box.label().isEmpty()) {
            out.add(text(s, content.label(), CableBoxContent.fit(box.label(), content.room()), content.rotated()));
        }
        return out;
    }

    private static Primitive text(Styles s, Pt at, CableBoxContent.Fitted fitted, boolean rotated) {
        var label = Art.text(at.x(), at.y(), fitted.text(), fitted.size(), 400, Anchor.MIDDLE, s.palette().caption());
        return rotated ? label.rotated(-90) : label;
    }

    static List<Primitive> contacts(Styles s, CableBox box) {
        List<Primitive> out = new ArrayList<>();
        for (CableBox.WirePoint wire : box.wires()) {
            String ring = wire.colour() == WireColour.GREEN_YELLOW ? Colours.YELLOW : s.palette().sheet();
            out.add(new Primitive.Circle(wire.pt().x(), wire.pt().y(),
                    CableBoxContent.DOT_R - CableBoxContent.DOT_STROKE / 2.0,
                    Style.box(Colours.of(wire.colour()), ring, CableBoxContent.DOT_STROKE)));
        }
        return out;
    }
}
