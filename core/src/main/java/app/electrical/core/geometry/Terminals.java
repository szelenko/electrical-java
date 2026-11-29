package app.electrical.core.geometry;

import static app.electrical.core.geometry.Geometry.MODULE;
import static app.electrical.core.geometry.Geometry.VBLOCK_FIRST;
import static app.electrical.core.geometry.Geometry.VBLOCK_INSET;
import static app.electrical.core.geometry.Geometry.VBLOCK_PITCH;

import app.electrical.core.model.CableSide;
import app.electrical.core.model.ContactSide;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Wire;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Terminal points of elements and blocks, endpoint points and directions, and the polyline of a wire. */
public final class Terminals {

    private Terminals() {
    }

    /** Where a pole endpoint sits on its element: slot {@code slot} of {@code slots} on the top or bottom edge. */
    public record Slot(int slot, int slots, boolean top) {
    }

    /** A terminal of an element with its drawing point. */
    public record ElementTerminal(PoleSide side, int index, int x, int y, int slots) {
    }

    /** Direction a wire leaves a cable wire point, by the side of its box. */
    public static Direction cableWireDirection(CableSide side) {
        return switch (side) {
            case TOP -> Direction.DOWN;
            case BOTTOM -> Direction.UP;
            case LEFT -> Direction.RIGHT;
            case RIGHT -> Direction.LEFT;
        };
    }

    /** Y of rail-block contact {@code k} (0 = top). */
    public static int railContactY(BlockBox box, int k) {
        return box.y() + VBLOCK_PITCH * k + VBLOCK_FIRST;
    }

    /** True when the contact side belongs to the kind of block (row: top/bottom, rail: left/right). */
    public static boolean sideFitsBlock(BlockBox box, ContactSide side) {
        return box.onRail() ? side == ContactSide.LEFT || side == ContactSide.RIGHT
                : side == ContactSide.TOP || side == ContactSide.BOTTOM;
    }

    /**
     * Slot of terminal {@code index} on {@code side} of an element box: a device pole {@code i} takes slot {@code i}
     * ({@code n} = poles, +1 with a coil whose A1 / A2 take the last slot), an ATS or accessory role takes its position
     * in the drawing-order list of that side. Empty when the terminal does not exist.
     */
    public static Optional<Slot> slot(ElementBox box, PoleSide side, int index) {
        if (index < 0) {
            return Optional.empty();
        }
        if (side == PoleSide.COIL) {
            if (!box.coil() || index > 1) {
                return Optional.empty();
            }
            boolean input = index == 0;
            return Optional.of(new Slot(box.poleCount(), box.poleCount() + 1, input != box.sidesSwapped()));
        }
        boolean top = (side == PoleSide.INPUT) != box.sidesSwapped();
        if (box.roles().isPresent()) {
            List<Integer> list = box.roles().get().side(side == PoleSide.INPUT);
            int slot = list.indexOf(index);
            return slot < 0 ? Optional.empty() : Optional.of(new Slot(slot, list.size(), top));
        }
        int count = side == PoleSide.INPUT ? box.poleCount() : box.outputCount();
        if (index >= count) {
            return Optional.empty();
        }
        return Optional.of(new Slot(index, count + (box.coil() ? 1 : 0), top));
    }

    /** Every terminal of an element box in drawing order: input edge, output edge, then the coil. */
    public static List<ElementTerminal> elementTerminals(ElementBox box) {
        List<ElementTerminal> out = new ArrayList<>();
        for (PoleSide side : new PoleSide[] {PoleSide.INPUT, PoleSide.OUTPUT}) {
            List<Integer> indices = new ArrayList<>();
            if (box.roles().isPresent()) {
                indices.addAll(box.roles().get().side(side == PoleSide.INPUT));
            } else {
                int count = side == PoleSide.INPUT ? box.poleCount() : box.outputCount();
                for (int i = 0; i < count; i++) {
                    indices.add(i);
                }
            }
            for (int i : indices) {
                add(out, box, side, i);
            }
        }
        if (box.coil()) {
            add(out, box, PoleSide.COIL, 0);
            add(out, box, PoleSide.COIL, 1);
        }
        return out;
    }

    private static void add(List<ElementTerminal> out, ElementBox box, PoleSide side, int index) {
        slot(box, side, index).ifPresent(spot -> out.add(new ElementTerminal(side, index,
                Geometry.terminalX(box.x(), box.widthModules(), spot.slot(), spot.slots()),
                spot.top() ? box.y() : box.y() + box.h(), spot.slots())));
    }

    /** Point of an endpoint; empty when the element, block, cable wire or feed (or the index or side) does not exist. */
    public static Optional<Pt> endpointPoint(Layout layout, Endpoint endpoint) {
        return switch (endpoint) {
            case Endpoint.PoleTerminal pole -> {
                ElementBox box = layout.elements().get(pole.elementId());
                Optional<Slot> spot = box == null ? Optional.empty() : slot(box, pole.side(), pole.poleIndex());
                if (spot.isEmpty()) {
                    yield Optional.empty();
                }
                yield Optional.of(new Pt(Geometry.terminalX(box.x(), box.widthModules(), spot.get().slot(),
                        spot.get().slots()), spot.get().top() ? box.y() : box.y() + box.h()));
            }
            case Endpoint.BlockTerminal terminal -> {
                BlockBox box = layout.blocks().get(terminal.terminalBlockId());
                if (box == null || terminal.terminalIndex() < 0 || terminal.terminalIndex() >= box.terminalCount()
                        || !sideFitsBlock(box, terminal.contactSide())) {
                    yield Optional.empty();
                }
                if (!box.onRail()) {
                    yield Optional.of(new Pt(
                            Geometry.terminalX(box.x(), box.widthModules(), terminal.terminalIndex(), box.terminalCount()),
                            terminal.contactSide() == ContactSide.TOP ? box.y() : box.y() + box.h()));
                }
                yield Optional.of(new Pt(
                        terminal.contactSide() == ContactSide.LEFT ? box.x() + VBLOCK_INSET
                                : box.x() + MODULE - VBLOCK_INSET,
                        railContactY(box, terminal.terminalIndex())));
            }
            case Endpoint.CableWireRef wire -> Optional.ofNullable(layout.cableWires().get(wire.cableWireId()))
                    .map(CableWireSpot::pt);
            case Endpoint.BusbarFeed feed -> {
                BusbarBox box = layout.busbars().get(feed.busbarId());
                yield box == null ? Optional.empty() : Optional.ofNullable(box.feeds().get(feed.feedIndex()));
            }
        };
    }

    /** Direction a wire leaves the endpoint (away from the body); empty for an unknown endpoint. */
    public static Optional<Direction> endpointDirection(Layout layout, Endpoint endpoint) {
        return switch (endpoint) {
            case Endpoint.PoleTerminal pole -> {
                ElementBox box = layout.elements().get(pole.elementId());
                Optional<Slot> spot = box == null ? Optional.empty() : slot(box, pole.side(), pole.poleIndex());
                yield spot.map(s -> s.top() ? Direction.UP : Direction.DOWN);
            }
            case Endpoint.BlockTerminal terminal -> {
                BlockBox box = layout.blocks().get(terminal.terminalBlockId());
                if (box == null || !sideFitsBlock(box, terminal.contactSide())) {
                    yield Optional.empty();
                }
                yield Optional.of(switch (terminal.contactSide()) {
                    case TOP -> Direction.UP;
                    case BOTTOM -> Direction.DOWN;
                    case LEFT -> Direction.LEFT;
                    case RIGHT -> Direction.RIGHT;
                });
            }
            case Endpoint.CableWireRef wire -> Optional.ofNullable(layout.cableWires().get(wire.cableWireId()))
                    .map(spot -> cableWireDirection(spot.side()));
            case Endpoint.BusbarFeed feed -> {
                BusbarBox box = layout.busbars().get(feed.busbarId());
                yield box != null && box.feeds().containsKey(feed.feedIndex()) ? Optional.of(box.dir())
                        : Optional.empty();
            }
        };
    }

    /** The polyline drawn for a wire: start, bends verbatim, end; empty when an endpoint is unknown. */
    public static Optional<List<Pt>> wirePolyline(Layout layout, Wire wire) {
        Optional<Pt> start = endpointPoint(layout, wire.start());
        Optional<Pt> end = endpointPoint(layout, wire.end());
        if (start.isEmpty() || end.isEmpty()) {
            return Optional.empty();
        }
        List<Pt> points = new ArrayList<>();
        points.add(start.get());
        wire.bends().forEach(b -> points.add(new Pt(b.x(), b.y())));
        points.add(end.get());
        return Optional.of(points);
    }

    /** Bounding box of the drawing extended by bends that lie outside it. */
    public static Bounds viewBounds(Layout layout, List<Wire> wires) {
        int minX = 0;
        int minY = 0;
        int maxX = layout.width();
        int maxY = layout.height();
        for (Wire wire : wires) {
            for (var bend : wire.bends()) {
                minX = Math.min(minX, bend.x());
                minY = Math.min(minY, bend.y());
                maxX = Math.max(maxX, bend.x());
                maxY = Math.max(maxY, bend.y());
            }
        }
        return new Bounds(minX, minY, maxX - minX, maxY - minY);
    }

    /** A rectangle in tenths of a millimetre. */
    public record Bounds(int x, int y, int w, int h) {
    }
}
