package app.electrical.core.geometry;

import java.util.ArrayList;
import java.util.List;

/** A command of a drawn path in tenths of a millimetre (an SVG-like subset: move, line, circular arc). */
public sealed interface PathCommand {

    record MoveTo(double x, double y) implements PathCommand {
    }

    record LineTo(double x, double y) implements PathCommand {
    }

    /** Circular arc of radius {@code r} to {@code (x, y)}; {@code sweep} = positive angle direction (SVG sweep flag 1). */
    record ArcTo(double r, boolean sweep, double x, double y) implements PathCommand {
    }

    /**
     * The polyline with rounded corners (drawing only; the stored bends are unchanged). At every turn the corner is
     * replaced by a circular arc of radius {@code min(3 mm, half the incoming segment, half the outgoing segment)};
     * collinear points, reversals and zero-length segments get no arc.
     */
    static List<PathCommand> rounded(List<Pt> points) {
        List<Pt> pts = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            if (i == 0 || !points.get(i).equals(points.get(i - 1))) {
                pts.add(points.get(i));
            }
        }
        List<PathCommand> out = new ArrayList<>();
        if (pts.isEmpty()) {
            return out;
        }
        out.add(new MoveTo(pts.get(0).x(), pts.get(0).y()));
        for (int i = 1; i < pts.size(); i++) {
            Pt cur = pts.get(i);
            Pt prev = pts.get(i - 1);
            if (i + 1 >= pts.size()) {
                out.add(new LineTo(cur.x(), cur.y()));
                break;
            }
            Pt next = pts.get(i + 1);
            double inLen = Math.hypot(cur.x() - prev.x(), cur.y() - prev.y());
            double outLen = Math.hypot(next.x() - cur.x(), next.y() - cur.y());
            double inX = (cur.x() - prev.x()) / inLen;
            double inY = (cur.y() - prev.y()) / inLen;
            double outX = (next.x() - cur.x()) / outLen;
            double outY = (next.y() - cur.y()) / outLen;
            double cross = inX * outY - inY * outX;
            if (Math.abs(cross) < 1e-9) {
                out.add(new LineTo(cur.x(), cur.y()));
                continue;
            }
            double r = Math.min(Geometry.CORNER_RADIUS, Math.min(inLen / 2, outLen / 2));
            out.add(new LineTo(cur.x() - r * inX, cur.y() - r * inY));
            out.add(new ArcTo(r, cross > 0, cur.x() + r * outX, cur.y() + r * outY));
        }
        return out;
    }
}
