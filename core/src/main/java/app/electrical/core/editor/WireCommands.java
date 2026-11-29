package app.electrical.core.editor;

import static app.electrical.core.editor.Edit.define;
import static app.electrical.core.editor.Edit.reject;

import app.electrical.core.geometry.Layout;
import app.electrical.core.geometry.PanelLayout;
import app.electrical.core.geometry.Pt;
import app.electrical.core.geometry.Terminals;
import app.electrical.core.model.Bend;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.Limits;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Commands on panel wires: adding, restyling and bend editing. */
public final class WireCommands {

    /** A wire to add; {@code bends} is the drawn route in integer tenths of a millimetre (every segment orthogonal). */
    public record NewWire(String id, Endpoint start, Endpoint end, WireColour colour, CrossSection crossSection,
            List<Pt> bends) {
        public NewWire {
            bends = List.copyOf(bends);
        }
    }

    private WireCommands() {
    }

    private record WireAt(int index, Wire wire) {
    }

    private static WireAt wireAt(PanelContent content, String id) {
        for (int i = 0; i < content.wires().size(); i++) {
            if (content.wires().get(i).id().equals(id)) {
                return new WireAt(i, content.wires().get(i));
            }
        }
        throw reject(Rejection.NOT_FOUND, id);
    }

    /** Adds a wire between two existing terminals along the bends the user drew (no automatic route). */
    public static Command addWire(NewWire spec) {
        return define(content -> {
            if (content.wires().size() >= Limits.MAX_WIRES) {
                throw reject(Rejection.LIMIT, "wires");
            }
            Edit.requireFreeId(content, spec.id());
            Layout layout = PanelLayout.compute(content);
            Optional<Pt> startPt = Terminals.endpointPoint(layout, spec.start());
            Optional<Pt> endPt = Terminals.endpointPoint(layout, spec.end());
            if (startPt.isEmpty() || endPt.isEmpty()) {
                throw reject(Rejection.NOT_FOUND, "endpoint");
            }
            if (spec.start().nodeKey().equals(spec.end().nodeKey())) {
                throw reject(Rejection.SAME_TERMINAL);
            }
            List<Pt> bends = spec.bends();
            if (bends.size() > Limits.MAX_BENDS_PER_WIRE) {
                throw reject(Rejection.LIMIT, "bends");
            }
            List<Pt> route = new ArrayList<>();
            route.add(startPt.get());
            route.addAll(bends);
            route.add(endPt.get());
            for (int i = 1; i < route.size(); i++) {
                if (route.get(i).x() != route.get(i - 1).x() && route.get(i).y() != route.get(i - 1).y()) {
                    throw reject(Rejection.INVALID, "orthogonal");
                }
            }
            for (Pt b : bends) {
                if (b.x() < 0 || b.y() < 0 || b.x() > Limits.MAX_COORD_U || b.y() > Limits.MAX_COORD_U) {
                    throw reject(Rejection.LIMIT, "coordinates");
                }
            }
            if (Edit.totalBends(content) + bends.size() > Limits.MAX_TOTAL_BENDS) {
                throw reject(Rejection.LIMIT, "bends");
            }
            Wire wire = new Wire(spec.id(), spec.colour(), spec.crossSection(), spec.start(), spec.end(),
                    Routes.toBends(bends));
            return Edit.Done.of(Edit.withWires(content, Edit.append(content.wires(), wire)));
        });
    }

    public static Command removeWire(String id) {
        return define(content -> {
            WireAt at = wireAt(content, id);
            return Edit.Done.of(Edit.withWires(content, Edit.removeAt(content.wires(), at.index())));
        });
    }

    /** Changes the colour and/or the cross-section of a wire; an absent value stays. */
    public static Command updateWire(String id, Optional<WireColour> colour, Optional<CrossSection> crossSection) {
        return define(content -> {
            WireAt at = wireAt(content, id);
            Wire wire = at.wire();
            WireColour newColour = colour.orElse(wire.colour());
            CrossSection newSection = crossSection.orElse(wire.crossSection());
            if (newColour == wire.colour() && newSection == wire.crossSection()) {
                return Edit.Done.of(content);
            }
            return Edit.Done.of(replace(content, at.index(),
                    new Wire(id, newColour, newSection, wire.start(), wire.end(), wire.bends())));
        });
    }

    private static PanelContent replace(PanelContent content, int index, Wire wire) {
        return Edit.withWires(content, Edit.replaceAt(content.wires(), index, wire));
    }

    private record Path(Layout layout, Routes.WirePath path) {
    }

    private static Path pathOf(PanelContent content, Wire wire) {
        Layout layout = PanelLayout.compute(content);
        Optional<Pt> start = Terminals.endpointPoint(layout, wire.start());
        Optional<Pt> end = Terminals.endpointPoint(layout, wire.end());
        if (start.isEmpty() || end.isEmpty()) {
            throw reject(Rejection.NOT_FOUND, wire.id());
        }
        return new Path(layout, new Routes.WirePath(start.get(), end.get(), Routes.bendPoints(wire)));
    }

    private static PanelContent withBends(PanelContent content, int index, Wire wire, List<Pt> bends) {
        List<Bend> next = Routes.toBends(bends);
        if (next.equals(wire.bends())) {
            return content;
        }
        return replace(content, index, new Wire(wire.id(), wire.colour(), wire.crossSection(), wire.start(),
                wire.end(), next));
    }

    /** Moves bend {@code k} of a wire; the neighbouring points keep the route orthogonal. */
    public static Command moveBend(String wireId, int k, Pt to) {
        return define(content -> {
            WireAt at = wireAt(content, wireId);
            if (k < 0 || k >= at.wire().bends().size()) {
                throw reject(Rejection.NOT_FOUND, "bend " + k);
            }
            Path p = pathOf(content, at.wire());
            return Edit.Done.of(withBends(content, at.index(), at.wire(), Routes.moveBend(p.path(), k, to)));
        });
    }

    /** Inserts a collinear bend on segment {@code segment} (0 = start to first bend) at the projection of a point. */
    public static Command insertBend(String wireId, int segment, Pt point) {
        return define(content -> {
            WireAt at = wireAt(content, wireId);
            if (at.wire().bends().size() >= Limits.MAX_BENDS_PER_WIRE
                    || Edit.totalBends(content) >= Limits.MAX_TOTAL_BENDS) {
                throw reject(Rejection.LIMIT, "bends");
            }
            Path p = pathOf(content, at.wire());
            List<Pt> bends = Routes.insertBend(p.path(), segment, point)
                    .orElseThrow(() -> reject(Rejection.NOT_FOUND, "segment " + segment));
            return Edit.Done.of(withBends(content, at.index(), at.wire(), bends));
        });
    }

    /** Removes a bend, re-aligning the next one; falls back to the automatic route when no orthogonal join exists. */
    public static Command removeBend(String wireId, int k) {
        return define(content -> {
            WireAt at = wireAt(content, wireId);
            if (k < 0 || k >= at.wire().bends().size()) {
                throw reject(Rejection.NOT_FOUND, "bend " + k);
            }
            Path p = pathOf(content, at.wire());
            List<Pt> bends = Routes.removeBend(p.path(), k)
                    .or(() -> Routes.autoRouteFor(p.layout(), at.wire())).orElse(List.of());
            if (Edit.totalBends(content) - at.wire().bends().size() + bends.size() > Limits.MAX_TOTAL_BENDS) {
                throw reject(Rejection.LIMIT, "bends");
            }
            return Edit.Done.of(withBends(content, at.index(), at.wire(), bends));
        });
    }

    /** Discards the user's bends and routes the wire automatically again. */
    public static Command resetRoute(String wireId) {
        return define(content -> {
            WireAt at = wireAt(content, wireId);
            List<Pt> bends = Routes.autoRouteFor(PanelLayout.compute(content), at.wire())
                    .orElseThrow(() -> reject(Rejection.NOT_FOUND, wireId));
            return Edit.Done.of(withBends(content, at.index(), at.wire(), bends));
        });
    }
}
