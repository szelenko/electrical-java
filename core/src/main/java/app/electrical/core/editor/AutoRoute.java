package app.electrical.core.editor;

import static app.electrical.core.geometry.Geometry.CABLE_GAP;
import static app.electrical.core.geometry.Geometry.CABLE_LINE_GAP;
import static app.electrical.core.geometry.Geometry.SHEET_INSET;
import static app.electrical.core.geometry.Geometry.STUB;

import app.electrical.core.geometry.CableBox;
import app.electrical.core.geometry.CableWireSpot;
import app.electrical.core.geometry.Direction;
import app.electrical.core.geometry.Layout;
import app.electrical.core.geometry.Pt;
import app.electrical.core.geometry.Terminals;
import app.electrical.core.model.CableSide;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/** Automatic orthogonal route between two terminals (editor only): stub, horizontal channel, stub. */
public final class AutoRoute {

    private AutoRoute() {
    }

    static boolean samePt(Pt a, Pt b) {
        return a.x() == b.x() && a.y() == b.y();
    }

    static boolean routeEquals(List<Pt> a, List<Pt> b) {
        return a.equals(b);
    }

    /** Removes duplicate and collinear points; start and end are kept out of the result. */
    public static List<Pt> simplifyRoute(Pt start, List<Pt> bends, Pt end) {
        List<Pt> all = new ArrayList<>();
        all.add(start);
        all.addAll(bends);
        all.add(end);
        List<Pt> out = new ArrayList<>();
        out.add(start);
        for (int i = 1; i < all.size() - 1; i++) {
            Pt prev = out.get(out.size() - 1);
            Pt cur = all.get(i);
            Pt next = all.get(i + 1);
            if (samePt(prev, cur)) {
                continue;
            }
            // A collinear middle point is dropped only when the direction is kept; a backtrack stays.
            boolean straightX = prev.x() == cur.x() && cur.x() == next.x()
                    && (long) (cur.y() - prev.y()) * (next.y() - cur.y()) >= 0;
            boolean straightY = prev.y() == cur.y() && cur.y() == next.y()
                    && (long) (cur.x() - prev.x()) * (next.x() - cur.x()) >= 0;
            if (straightX || straightY) {
                continue;
            }
            out.add(cur);
        }
        return new ArrayList<>(out.subList(1, out.size()));
    }

    private static boolean isVertical(Direction d) {
        return d == Direction.UP || d == Direction.DOWN;
    }

    private static Pt transpose(Pt p) {
        return new Pt(p.y(), p.x());
    }

    private static Direction transposed(Direction d) {
        return switch (d) {
            case LEFT -> Direction.UP;
            case RIGHT -> Direction.DOWN;
            case UP -> Direction.LEFT;
            case DOWN -> Direction.RIGHT;
        };
    }

    /** JS-style {@code Math.round(sum / 2)} for an integer sum (half up). */
    private static int halfUp(int sum) {
        return Math.floorDiv(sum + 1, 2);
    }

    /** Both ends leave vertically: stub, horizontal channel, stub. */
    private static List<Pt> routeVertical(Pt start, Direction startDir, Pt end, Direction endDir) {
        int ds = startDir == Direction.DOWN ? 1 : -1;
        int de = endDir == Direction.DOWN ? 1 : -1;
        int s1y = start.y() + ds * STUB;
        int e1y = end.y() + de * STUB;

        // The channel must not run back through a stub: y >= s1y when leaving down, y <= s1y when up.
        long lo = Long.MIN_VALUE;
        long hi = Long.MAX_VALUE;
        if (ds == 1) {
            lo = Math.max(lo, s1y);
        } else {
            hi = Math.min(hi, s1y);
        }
        if (de == 1) {
            lo = Math.max(lo, e1y);
        } else {
            hi = Math.min(hi, e1y);
        }
        if (lo <= hi) {
            boolean loFinite = lo != Long.MIN_VALUE;
            boolean hiFinite = hi != Long.MAX_VALUE;
            int y = loFinite && hiFinite ? halfUp((int) (lo + hi)) : loFinite ? (int) lo : (int) hi;
            return simplifyRoute(start, List.of(new Pt(start.x(), y), new Pt(end.x(), y)), end);
        }
        int xm = halfUp(start.x() + end.x());
        if (xm == start.x() || xm == end.x()) {
            xm = Math.max(start.x(), end.x()) + 2 * STUB;
        }
        return simplifyRoute(start, List.of(new Pt(start.x(), s1y), new Pt(xm, s1y), new Pt(xm, e1y),
                new Pt(end.x(), e1y)), end);
    }

    /** {@code start} leaves vertically ({@code vDir}), {@code end} is entered horizontally from {@code hDir}. */
    private static List<Pt> routeMixed(Pt start, Direction vDir, Pt end, Direction hDir) {
        int dv = vDir == Direction.DOWN ? 1 : -1;
        int dh = hDir == Direction.RIGHT ? 1 : -1;
        // One elbow: straight along the stub direction, then into the contact from its open side.
        if ((end.y() - start.y()) * dv >= STUB && (start.x() - end.x()) * dh >= STUB) {
            return simplifyRoute(start, List.of(new Pt(start.x(), end.y())), end);
        }
        int s1y = start.y() + dv * STUB;
        int e1x = end.x() + dh * STUB;
        return simplifyRoute(start, List.of(new Pt(start.x(), s1y), new Pt(e1x, s1y), new Pt(e1x, end.y())), end);
    }

    /**
     * Route from {@code start} (leaving in {@code startDir}) to {@code end} (entered from {@code endDir}): at most 4
     * bends, no obstacle avoidance. Returns the bends only.
     */
    public static List<Pt> autoRoute(Pt start, Direction startDir, Pt end, Direction endDir) {
        boolean sv = isVertical(startDir);
        boolean ev = isVertical(endDir);
        if (sv && ev) {
            return routeVertical(start, startDir, end, endDir);
        }
        if (!sv && !ev) {
            List<Pt> out = new ArrayList<>();
            for (Pt p : routeVertical(transpose(start), transposed(startDir), transpose(end), transposed(endDir))) {
                out.add(transpose(p));
            }
            return out;
        }
        if (sv) {
            return routeMixed(start, startDir, end, endDir);
        }
        List<Pt> reversed = new ArrayList<>(routeMixed(end, endDir, start, startDir));
        java.util.Collections.reverse(reversed);
        return reversed;
    }

    private static final class LineGeometry {
        final int d0;
        final int d1;
        final List<int[]> spans = new ArrayList<>();

        LineGeometry(int d0, int d1) {
            this.d0 = d0;
            this.d1 = d1;
        }
    }

    /**
     * The along-side coordinate at which a wire may cross the line: the wire's own coordinate when it already has
     * room in a gap (a quarter of {@code CABLE_GAP} clear on both sides), otherwise the centre of the nearest gap
     * between the boxes, or half a gap before the first / past the last box.
     */
    private static int crossingAlong(List<int[]> spans, int along) {
        int clear = CABLE_GAP / 4;
        int[] first = spans.get(0);
        int[] last = spans.get(spans.size() - 1);
        List<Integer> candidates = new ArrayList<>();
        // half a gap before the first box, unless that would run along the sheet border
        if (first[0] - CABLE_GAP / 2 >= SHEET_INSET) {
            candidates.add(first[0] - CABLE_GAP / 2);
        }
        boolean room = along <= first[0] - clear;
        for (int i = 0; i + 1 < spans.size(); i++) {
            int lo = spans.get(i)[1];
            int hi = spans.get(i + 1)[0];
            candidates.add(Math.floorDiv(lo + hi, 2));
            room |= along >= lo + clear && along <= hi - clear;
        }
        candidates.add(last[1] + CABLE_GAP / 2);
        room |= along >= last[1] + clear;
        if (room) {
            return along;
        }
        int best = candidates.get(0);
        for (int c : candidates) {
            if (Math.abs(c - along) < Math.abs(best - along)) {
                best = c;
            }
        }
        return best;
    }

    /**
     * Wrapped cable lines: the points a wire runs through, from the cable wire point outwards, to cross the inner
     * lines of its cable side (inputs and outputs alike). It first runs towards the rails into the gap in front of
     * its own line, then through a gap of each inner line, and ends on the far edge of the innermost line (the point
     * the usual auto-route continues from). Empty when no inner line exists.
     */
    public static List<Pt> cableLead(Layout layout, String cableWireId) {
        CableWireSpot spot = layout.cableWires().get(cableWireId);
        if (spot == null) {
            return List.of();
        }
        Optional<CableBox> own = layout.cableBoxes().stream().filter(b -> b.id().equals(spot.cableId())).findFirst();
        if (own.isEmpty()) {
            return List.of();
        }
        CableBox ownBox = own.get();
        // the inner lines are the higher lines of the same side (inputs and outputs alike)
        List<CableBox> inner = layout.cableBoxes().stream()
                .filter(b -> b.side() == ownBox.side() && b.line() > ownBox.line()).toList();
        if (inner.isEmpty()) {
            return List.of();
        }
        Direction dir = Terminals.cableWireDirection(ownBox.side());
        boolean horizontal = ownBox.side() == CableSide.TOP || ownBox.side() == CableSide.BOTTOM;
        int sign = dir == Direction.DOWN || dir == Direction.RIGHT ? 1 : -1;

        Map<Integer, LineGeometry> byLine = new TreeMap<>();
        for (CableBox b : inner) {
            LineGeometry g = byLine.computeIfAbsent(b.line(), k -> new LineGeometry(
                    horizontal ? b.y() : b.x(), horizontal ? b.y() + b.h() : b.x() + b.w()));
            g.spans.add(horizontal ? new int[] {b.x(), b.x() + b.w()} : new int[] {b.y(), b.y() + b.h()});
        }
        List<LineGeometry> lines = new ArrayList<>(byLine.values());
        for (LineGeometry g : lines) {
            g.spans.sort((a, b) -> Integer.compare(a[0], b[0]));
        }

        int along = horizontal ? spot.pt().x() : spot.pt().y();
        int channel = (horizontal ? spot.pt().y() : spot.pt().x()) + sign * CABLE_LINE_GAP / 2;
        List<Pt> out = new ArrayList<>();
        out.add(point(horizontal, along, channel));
        for (int i = 0; i < lines.size(); i++) {
            LineGeometry g = lines.get(i);
            along = crossingAlong(g.spans, along);
            out.add(point(horizontal, along, channel));
            int far = sign > 0 ? g.d1 : g.d0;
            if (i == lines.size() - 1) {
                out.add(point(horizontal, along, far));
            } else {
                channel = far + sign * CABLE_LINE_GAP / 2;
                out.add(point(horizontal, along, channel));
            }
        }
        // a straight pass (no sideways jog) repeats a point
        List<Pt> result = new ArrayList<>();
        for (int i = 0; i < out.size(); i++) {
            if (i == 0 || !samePt(out.get(i), out.get(i - 1))) {
                result.add(out.get(i));
            }
        }
        return result;
    }

    private static Pt point(boolean horizontal, int along, int depth) {
        return horizontal ? new Pt(along, depth) : new Pt(depth, along);
    }
}
