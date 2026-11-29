package app.electrical.core.editor;

import static app.electrical.core.editor.AutoRoute.routeEquals;
import static app.electrical.core.editor.AutoRoute.samePt;

import app.electrical.core.geometry.Direction;
import app.electrical.core.geometry.Layout;
import app.electrical.core.geometry.PanelLayout;
import app.electrical.core.geometry.Pt;
import app.electrical.core.geometry.Terminals;
import app.electrical.core.model.Bend;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.Limits;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Wire;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Wire route maintenance: repair after endpoints moved, fresh routes and bend editing. */
public final class Routes {

    private Routes() {
    }

    /** A wire's geometry for bend editing: its end points and the user's bends. */
    public record WirePath(Pt start, Pt end, List<Pt> bends) {
        public WirePath {
            bends = List.copyOf(bends);
        }
    }

    /** A mutable point used while a route is being edited. */
    private static final class MPt {
        int x;
        int y;

        MPt(Pt p) {
            this.x = p.x();
            this.y = p.y();
        }

        MPt(int x, int y) {
            this.x = x;
            this.y = y;
        }

        Pt pt() {
            return new Pt(x, y);
        }
    }

    private static int clampCoord(long v) {
        return (int) Math.min(Limits.MAX_COORD_U, Math.max(0, v));
    }

    private static boolean inRange(Pt p) {
        return p.x() >= 0 && p.y() >= 0 && p.x() <= Limits.MAX_COORD_U && p.y() <= Limits.MAX_COORD_U;
    }

    private static Pt clampPt(double x, double y) {
        return new Pt(clampCoord(Math.round(x)), clampCoord(Math.round(y)));
    }

    /** The bends of a wire as points. */
    public static List<Pt> bendPoints(Wire wire) {
        List<Pt> out = new ArrayList<>(wire.bends().size());
        wire.bends().forEach(b -> out.add(new Pt(b.x(), b.y())));
        return out;
    }

    /** Bends from points. */
    public static List<Bend> toBends(List<Pt> points) {
        List<Bend> out = new ArrayList<>(points.size());
        points.forEach(p -> out.add(new Bend(p.x(), p.y())));
        return out;
    }

    private record Ends(Pt start, Pt end, Direction startDir, Direction endDir, List<Pt> startLead,
            List<Pt> endLead) {
    }

    /** The automatic route (bends only) of a wire with these ends, including the passes through inner cable lines. */
    private static List<Pt> routeOf(Ends e) {
        if (e.startLead().isEmpty() && e.endLead().isEmpty()) {
            return AutoRoute.autoRoute(e.start(), e.startDir(), e.end(), e.endDir());
        }
        Pt from = e.startLead().isEmpty() ? e.start() : e.startLead().get(e.startLead().size() - 1);
        Pt to = e.endLead().isEmpty() ? e.end() : e.endLead().get(e.endLead().size() - 1);
        List<Pt> middle = AutoRoute.autoRoute(from, e.startDir(), to, e.endDir());
        List<Pt> all = new ArrayList<>(e.startLead());
        all.addAll(middle);
        for (int i = e.endLead().size() - 1; i >= 0; i--) {
            all.add(e.endLead().get(i));
        }
        return AutoRoute.simplifyRoute(e.start(), all, e.end());
    }

    private static Optional<Ends> endsOf(Layout layout, Endpoint start, Endpoint end) {
        Optional<Pt> s = Terminals.endpointPoint(layout, start);
        Optional<Pt> e = Terminals.endpointPoint(layout, end);
        Optional<Direction> sd = Terminals.endpointDirection(layout, start);
        Optional<Direction> ed = Terminals.endpointDirection(layout, end);
        if (s.isEmpty() || e.isEmpty() || sd.isEmpty() || ed.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Ends(s.get(), e.get(), sd.get(), ed.get(),
                start instanceof Endpoint.CableWireRef w ? AutoRoute.cableLead(layout, w.cableWireId()) : List.of(),
                end instanceof Endpoint.CableWireRef w ? AutoRoute.cableLead(layout, w.cableWireId()) : List.of()));
    }

    /** The automatic route of a wire in the given layout (bends only), empty for unknown endpoints. */
    public static Optional<List<Pt>> autoRouteFor(Layout layout, Wire wire) {
        return endsOf(layout, wire.start(), wire.end()).map(Routes::routeOf);
    }

    private enum Axis { H, V }

    private static Axis axisOf(Pt a, Pt b) {
        if (a.x() == b.x() && a.y() != b.y()) {
            return Axis.V;
        }
        if (a.y() == b.y() && a.x() != b.x()) {
            return Axis.H;
        }
        return null;
    }

    private static Axis axisOf(MPt a, MPt b) {
        return axisOf(a.pt(), b.pt());
    }

    /** Re-anchors the end segments of a user route after its endpoints moved; empty when it cannot. */
    private static Optional<List<Pt>> reanchor(Ends old, Ends now, List<Pt> bends) {
        if (bends.isEmpty()) {
            return Optional.empty();
        }
        List<MPt> b = new ArrayList<>();
        bends.forEach(p -> b.add(new MPt(p)));
        List<Boolean> touched = new ArrayList<>();
        bends.forEach(p -> touched.add(false));
        Axis startAxis = axisOf(old.start(), bends.get(0));
        Axis endAxis = axisOf(old.end(), bends.get(bends.size() - 1));
        if (startAxis == null || endAxis == null) {
            return Optional.empty();
        }

        // Start side. `startAxis` is the orientation of the first segment.
        {
            MPt b0 = b.get(0);
            boolean aligned = startAxis == Axis.V ? now.start().x() == b0.x : now.start().y() == b0.y;
            if (!aligned) {
                Pt next = b.size() > 1 ? b.get(1).pt() : now.end();
                Axis nextAxis = axisOf(b0.pt(), next);
                if (nextAxis != null && nextAxis != startAxis) {
                    if (startAxis == Axis.V) {
                        b0.x = now.start().x();
                    } else {
                        b0.y = now.start().y();
                    }
                    touched.set(0, true);
                } else {
                    MPt elbow = startAxis == Axis.V ? new MPt(now.start().x(), b0.y) : new MPt(b0.x, now.start().y());
                    b.add(0, elbow);
                    touched.add(0, true);
                }
            }
        }
        // End side.
        {
            int i = b.size() - 1;
            MPt bl = b.get(i);
            boolean aligned = endAxis == Axis.V ? now.end().x() == bl.x : now.end().y() == bl.y;
            if (!aligned) {
                Pt prev = i > 0 ? b.get(i - 1).pt() : now.start();
                Axis prevAxis = axisOf(prev, bl.pt());
                if (prevAxis != null && prevAxis != endAxis) {
                    if (endAxis == Axis.V) {
                        bl.x = now.end().x();
                    } else {
                        bl.y = now.end().y();
                    }
                    touched.set(i, true);
                } else {
                    MPt elbow = endAxis == Axis.V ? new MPt(now.end().x(), bl.y) : new MPt(bl.x, now.end().y());
                    b.add(elbow);
                    touched.add(true);
                }
            }
        }
        // Normalise only the points this repair created or changed.
        List<Pt> keep = new ArrayList<>();
        for (int i = 0; i < b.size(); i++) {
            Pt prev = keep.isEmpty() ? now.start() : keep.get(keep.size() - 1);
            Pt cur = b.get(i).pt();
            Pt next = i + 1 < b.size() ? b.get(i + 1).pt() : now.end();
            if (touched.get(i)) {
                if (samePt(prev, cur)) {
                    continue;
                }
                if ((prev.x() == cur.x() && cur.x() == next.x()) || (prev.y() == cur.y() && cur.y() == next.y())) {
                    continue;
                }
            }
            keep.add(cur);
        }
        if (keep.size() > Limits.MAX_BENDS_PER_WIRE || !keep.stream().allMatch(Routes::inRange)) {
            return Optional.empty();
        }
        return Optional.of(keep);
    }

    private static boolean shifted(List<Pt> a, List<Pt> b, int dx, int dy) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i).x() + dx != b.get(i).x() || a.get(i).y() + dy != b.get(i).y()) {
                return false;
            }
        }
        return true;
    }

    private static List<Pt> repairWire(Ends oldE, Ends newE, List<Pt> bends) {
        int dsx = newE.start().x() - oldE.start().x();
        int dsy = newE.start().y() - oldE.start().y();
        int dex = newE.end().x() - oldE.end().x();
        int dey = newE.end().y() - oldE.end().y();
        // (a) both ends moved by the same delta (and so did the passes through inner cable lines)
        if (dsx == dex && dsy == dey
                && shifted(oldE.startLead(), newE.startLead(), dsx, dsy)
                && shifted(oldE.endLead(), newE.endLead(), dsx, dsy)) {
            List<Pt> moved = new ArrayList<>();
            bends.forEach(p -> moved.add(new Pt(p.x() + dsx, p.y() + dsy)));
            // never clamp (that could skew a segment): out-of-range routes are drawn again
            if (moved.stream().allMatch(Routes::inRange)) {
                return moved;
            }
            return routeOf(newE);
        }
        // (b) the route was the automatic one
        if (routeEquals(bends, routeOf(oldE))) {
            return routeOf(newE);
        }
        // (c) keep the user's bends, re-anchor the end segments
        return reanchor(oldE, newE, bends).orElseGet(() -> routeOf(newE));
    }

    /**
     * Repairs the routes of wires whose endpoints moved between {@code before} and {@code after} (same wires, same
     * ids): shift when both ends moved by the same vector, a fresh route when it was the automatic one, otherwise
     * re-anchor the end segments. Returns {@code after} itself when nothing changed.
     */
    public static PanelContent repairRoutes(PanelContent before, PanelContent after) {
        return repairRoutes(before, after, null);
    }

    /** Same, considering only the wires in {@code wireIds}. */
    public static PanelContent repairRoutes(PanelContent before, PanelContent after, Set<String> wireIds) {
        if (after.wires().isEmpty() || (before == after && wireIds == null)) {
            return after;
        }
        Layout layoutBefore = PanelLayout.compute(before);
        Layout layoutAfter = PanelLayout.compute(after);
        Map<String, Wire> oldById = new HashMap<>();
        before.wires().forEach(w -> oldById.put(w.id(), w));
        boolean changed = false;
        List<Wire> wires = new ArrayList<>(after.wires().size());
        for (Wire wire : after.wires()) {
            Wire old = oldById.get(wire.id());
            if ((wireIds != null && !wireIds.contains(wire.id())) || old == null) {
                wires.add(wire);
                continue;
            }
            Optional<Ends> oldE = endsOf(layoutBefore, old.start(), old.end());
            Optional<Ends> newE = endsOf(layoutAfter, wire.start(), wire.end());
            if (oldE.isEmpty() || newE.isEmpty()) {
                wires.add(wire);
                continue;
            }
            Ends o = oldE.get();
            Ends n = newE.get();
            if (samePt(o.start(), n.start()) && samePt(o.end(), n.end())
                    && o.startDir() == n.startDir() && o.endDir() == n.endDir()
                    && routeEquals(o.startLead(), n.startLead()) && routeEquals(o.endLead(), n.endLead())) {
                wires.add(wire);
                continue;
            }
            List<Bend> bends = toBends(repairWire(o, n, bendPoints(old)));
            if (bends.equals(wire.bends())) {
                wires.add(wire);
                continue;
            }
            changed = true;
            wires.add(new Wire(wire.id(), wire.colour(), wire.crossSection(), wire.start(), wire.end(), bends));
        }
        if (!changed) {
            return after;
        }
        return Edit.withWires(after, wires);
    }

    // ---- bend editing ----

    /**
     * Moves bend {@code k} to {@code to}. The shared coordinate of the neighbouring points follows (y of a
     * horizontal segment, x of a vertical one); terminal neighbours never move, so the bend's axis is locked against
     * them. Coordinates are clamped to the drawing grid.
     */
    public static List<Pt> moveBend(WirePath path, int k, Pt to) {
        List<MPt> pts = new ArrayList<>();
        pts.add(new MPt(path.start()));
        path.bends().forEach(p -> pts.add(new MPt(p)));
        pts.add(new MPt(path.end()));
        int i = k + 1;
        if (i < 1 || i >= pts.size() - 1) {
            return path.bends();
        }
        MPt p = pts.get(i);
        int lastIdx = pts.size() - 1;
        List<Pt> orig = new ArrayList<>();
        orig.add(path.start());
        orig.addAll(path.bends());
        orig.add(path.end());
        Pt clamped = clampPt(to.x(), to.y());
        int x = clamped.x();
        int y = clamped.y();
        for (int j : new int[] {i - 1, i + 1}) {
            MPt n = pts.get(j);
            Axis axis = axisOf(orig.get(i), orig.get(j));
            if (axis == null) {
                continue;
            }
            boolean terminal = j == 0 || j == lastIdx;
            if (terminal) {
                if (axis == Axis.H) {
                    y = n.y;
                } else {
                    x = n.x;
                }
            }
        }
        p.x = x;
        p.y = y;
        for (int j : new int[] {i - 1, i + 1}) {
            if (j == 0 || j == lastIdx) {
                continue;
            }
            MPt n = pts.get(j);
            Axis axis = axisOf(orig.get(i), orig.get(j));
            if (axis == Axis.H) {
                n.y = y;
            } else if (axis == Axis.V) {
                n.x = x;
            }
        }
        List<Pt> out = new ArrayList<>();
        for (int j = 1; j < lastIdx; j++) {
            out.add(pts.get(j).pt());
        }
        return out;
    }

    private static boolean isOrthogonal(MPt a, MPt b) {
        return a.x == b.x || a.y == b.y;
    }

    /**
     * Removes bend {@code k} and re-aligns the following bends so no diagonal appears. Empty when the remaining
     * terminals cannot be joined orthogonally (the caller then falls back to the auto route).
     */
    public static Optional<List<Pt>> removeBend(WirePath path, int k) {
        List<MPt> pts = new ArrayList<>();
        pts.add(new MPt(path.start()));
        path.bends().forEach(p -> pts.add(new MPt(p)));
        pts.add(new MPt(path.end()));
        int i = k + 1;
        if (i < 1 || i >= pts.size() - 1) {
            return Optional.empty();
        }
        Axis prevAxis = axisOf(pts.get(i - 1), pts.get(i));
        pts.remove(i);
        int last = pts.size() - 1;
        MPt prev = pts.get(i - 1);
        MPt next = pts.get(i);
        if (!isOrthogonal(prev, next)) {
            if (i < last) {
                // the segment prev -> removed bend kept its orientation: the next bend takes the shared coordinate
                if (prevAxis == Axis.H) {
                    next.y = prev.y;
                } else {
                    next.x = prev.x;
                }
            } else if (i - 1 > 0) {
                // the next point is the end terminal: move the previous bend onto its line instead
                if (prevAxis == Axis.H) {
                    prev.y = next.y;
                } else {
                    prev.x = next.x;
                }
            }
        }
        // Propagate: later bends follow the alternating orientation; a terminal cannot move.
        for (int j = 1; j <= last; j++) {
            MPt a = pts.get(j - 1);
            MPt b = pts.get(j);
            if (isOrthogonal(a, b)) {
                continue;
            }
            if (j == last || j < 2) {
                return Optional.empty();
            }
            Axis before = axisOf(pts.get(j - 2), a);
            if (before == Axis.H) {
                b.x = a.x;
            } else if (before == Axis.V) {
                b.y = a.y;
            } else {
                return Optional.empty();
            }
        }
        for (int j = 1; j <= last; j++) {
            if (!isOrthogonal(pts.get(j - 1), pts.get(j))) {
                return Optional.empty();
            }
        }
        List<Pt> out = new ArrayList<>();
        for (int j = 1; j < last; j++) {
            out.add(clampPt(pts.get(j).x, pts.get(j).y));
        }
        return Optional.of(out);
    }

    /** Projection parameter of {@code p} on the segment {@code a-b}, and the squared distance. */
    private record Projection(double d2, double t) {
    }

    private static Projection distToSegment(Pt p, Pt a, Pt b) {
        double dx = b.x() - a.x();
        double dy = b.y() - a.y();
        double len2 = dx * dx + dy * dy;
        double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((p.x() - a.x()) * dx + (p.y() - a.y()) * dy) / len2));
        double px = a.x() + t * dx;
        double py = a.y() + t * dy;
        return new Projection((p.x() - px) * (p.x() - px) + (p.y() - py) * (p.y() - py), t);
    }

    /** Index of the segment (0 = start to first bend) nearest to {@code point}. */
    public static int nearestSegment(WirePath path, Pt point) {
        List<Pt> pts = new ArrayList<>();
        pts.add(path.start());
        pts.addAll(path.bends());
        pts.add(path.end());
        int best = 0;
        double bestD = Double.POSITIVE_INFINITY;
        for (int s = 0; s < pts.size() - 1; s++) {
            double d2 = distToSegment(point, pts.get(s), pts.get(s + 1)).d2();
            if (d2 < bestD) {
                bestD = d2;
                best = s;
            }
        }
        return best;
    }

    /** Inserts a collinear bend on segment {@code segment} at the projection of {@code point}; empty at the cap. */
    public static Optional<List<Pt>> insertBend(WirePath path, int segment, Pt point) {
        if (path.bends().size() >= Limits.MAX_BENDS_PER_WIRE) {
            return Optional.empty();
        }
        List<Pt> pts = new ArrayList<>();
        pts.add(path.start());
        pts.addAll(path.bends());
        pts.add(path.end());
        if (segment < 0 || segment + 1 >= pts.size()) {
            return Optional.empty();
        }
        Pt a = pts.get(segment);
        Pt b = pts.get(segment + 1);
        double t = distToSegment(point, a, b).t();
        Pt bend = clampPt(a.x() + t * (b.x() - a.x()), a.y() + t * (b.y() - a.y()));
        List<Pt> bends = new ArrayList<>(path.bends());
        bends.add(segment, bend);
        return Optional.of(bends);
    }

    // ---- manual drawing ----

    /**
     * Snaps the rubber-band end to the horizontal or vertical line through {@code last} (the closer axis), on a 1 mm
     * grid.
     */
    public static Pt snapToAxis(Pt last, Pt pointer) {
        if (Math.abs(pointer.x() - last.x()) >= Math.abs(pointer.y() - last.y())) {
            return clampPt(Math.round(pointer.x() / 10.0) * 10.0, last.y());
        }
        return clampPt(last.x(), Math.round(pointer.y() / 10.0) * 10.0);
    }

    /**
     * Bends of a drawn wire when it is finished on {@code end}: the clicked bends plus, when the last point is not
     * aligned with the end contact, exactly one 90 degree elbow. The last segment arrives the way the contact is
     * entered: vertically for top/bottom contacts, horizontally for left/right ones ({@code endDir}).
     */
    public static List<Pt> finishDrawnRoute(Pt start, List<Pt> bends, Pt end, Direction endDir) {
        Pt last = bends.isEmpty() ? start : bends.get(bends.size() - 1);
        List<Pt> out = new ArrayList<>(bends);
        if (last.x() == end.x() || last.y() == end.y()) {
            return out;
        }
        boolean horizontal = endDir == Direction.LEFT || endDir == Direction.RIGHT;
        out.add(horizontal ? new Pt(last.x(), end.y()) : new Pt(end.x(), last.y()));
        return out;
    }
}
