package app.electrical.core.editor;

import app.electrical.core.geometry.Layout;
import app.electrical.core.geometry.PanelLayout;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.Element;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.Limits;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** Shared plumbing of the command classes: rejection by exception, lookups, content copies, wire cascades. */
final class Edit {

    /** Internal control flow: a command body refuses; {@link #define} turns it into a {@code Rejected} result. */
    static final class Refusal extends RuntimeException {
        final Rejection reason;
        final String detail;

        Refusal(Rejection reason, String detail) {
            super(reason.code(), null, false, false);
            this.reason = reason;
            this.detail = detail;
        }
    }

    /** A command body's result. */
    record Done(PanelContent content, int removedWires, boolean rephasedBusbar) {
        static Done of(PanelContent content) {
            return new Done(content, 0, false);
        }
    }

    @FunctionalInterface
    interface Body {
        Done run(PanelContent content);
    }

    private Edit() {
    }

    static Refusal reject(Rejection reason) {
        return new Refusal(reason, "");
    }

    static Refusal reject(Rejection reason, String detail) {
        return new Refusal(reason, detail);
    }

    static Command define(Body body) {
        return content -> {
            try {
                Done done = body.run(content);
                return new CommandResult.Applied(done.content(), done.removedWires(), done.rephasedBusbar());
            } catch (Refusal refusal) {
                return new CommandResult.Rejected(refusal.reason, refusal.detail);
            }
        };
    }

    /** Runs a nested command; a rejection of it becomes a rejection of the outer one. */
    static Done unwrap(CommandResult result) {
        return switch (result) {
            case CommandResult.Applied a -> new Done(a.content(), a.removedWires(), a.rephasedBusbar());
            case CommandResult.Rejected r -> throw reject(r.reason(), r.detail());
        };
    }

    // ---- content copies ----

    static PanelContent withRails(PanelContent c, List<Rail> rails) {
        return new PanelContent(c.railWidthModules(), c.inputCableSide(), c.outputCableSide(), c.inputCables(),
                c.outputCables(), c.terminalRow(), c.bottomTerminalRow(), rails, c.wires());
    }

    static PanelContent withWires(PanelContent c, List<Wire> wires) {
        return new PanelContent(c.railWidthModules(), c.inputCableSide(), c.outputCableSide(), c.inputCables(),
                c.outputCables(), c.terminalRow(), c.bottomTerminalRow(), c.rails(), wires);
    }

    static PanelContent withInputCables(PanelContent c, List<InputCable> cables) {
        return new PanelContent(c.railWidthModules(), c.inputCableSide(), c.outputCableSide(), cables,
                c.outputCables(), c.terminalRow(), c.bottomTerminalRow(), c.rails(), c.wires());
    }

    static PanelContent withOutputCables(PanelContent c, List<OutputCable> cables) {
        return new PanelContent(c.railWidthModules(), c.inputCableSide(), c.outputCableSide(), c.inputCables(),
                cables, c.terminalRow(), c.bottomTerminalRow(), c.rails(), c.wires());
    }

    static PanelContent withRailWidth(PanelContent c, int width) {
        return new PanelContent(width, c.inputCableSide(), c.outputCableSide(), c.inputCables(), c.outputCables(),
                c.terminalRow(), c.bottomTerminalRow(), c.rails(), c.wires());
    }

    static PanelContent withSides(PanelContent c, CableSide input, CableSide output) {
        return new PanelContent(c.railWidthModules(), input, output, c.inputCables(), c.outputCables(),
                c.terminalRow(), c.bottomTerminalRow(), c.rails(), c.wires());
    }

    static PanelContent withRow(PanelContent c, Row row, List<TerminalBlock> blocks) {
        return row == Row.TOP
                ? new PanelContent(c.railWidthModules(), c.inputCableSide(), c.outputCableSide(), c.inputCables(),
                        c.outputCables(), blocks, c.bottomTerminalRow(), c.rails(), c.wires())
                : new PanelContent(c.railWidthModules(), c.inputCableSide(), c.outputCableSide(), c.inputCables(),
                        c.outputCables(), c.terminalRow(), blocks, c.rails(), c.wires());
    }

    static PanelContent replaceRail(PanelContent c, int index, Rail rail) {
        List<Rail> rails = new ArrayList<>(c.rails());
        rails.set(index, rail);
        return withRails(c, rails);
    }

    static Rail withElements(Rail r, List<Element> elements) {
        return new Rail(r.id(), r.spacingTenths(), elements, r.terminalBlocks(), r.busbars());
    }

    static TerminalBlock withBlockOffset(TerminalBlock b, int offset) {
        return new TerminalBlock(b.id(), offset, b.widthModules(), b.terminalCount(), b.colour(), b.label());
    }

    static Rail withBlocks(Rail r, List<TerminalBlock> blocks) {
        return new Rail(r.id(), r.spacingTenths(), r.elements(), blocks, r.busbars());
    }

    static Rail withBusbars(Rail r, List<Busbar> busbars) {
        return new Rail(r.id(), r.spacingTenths(), r.elements(), r.terminalBlocks(), busbars);
    }

    static <T> List<T> replaceAt(List<T> list, int index, T value) {
        List<T> out = new ArrayList<>(list);
        out.set(index, value);
        return out;
    }

    static <T> List<T> removeAt(List<T> list, int index) {
        List<T> out = new ArrayList<>(list);
        out.remove(index);
        return out;
    }

    static <T> List<T> append(List<T> list, T value) {
        List<T> out = new ArrayList<>(list);
        out.add(value);
        return out;
    }

    // ---- ordering: elements and blocks stay sorted by offset ----

    private static boolean sortedByOffset(List<? extends app.electrical.core.model.RailItem> items) {
        for (int i = 1; i < items.size(); i++) {
            if (items.get(i - 1).offsetModules() > items.get(i).offsetModules()) {
                return false;
            }
        }
        return true;
    }

    /** Keeps elements, blocks and busbars of the rail ordered by offset; the same rail when already ordered. */
    static Rail sortedRail(Rail rail) {
        boolean elementsOk = sortedByOffset(rail.elements());
        boolean blocksOk = sortedByOffset(rail.terminalBlocks());
        List<Element> elements = elementsOk ? rail.elements()
                : rail.elements().stream().sorted(Comparator.comparingInt(Element::offsetModules)).toList();
        // busbars follow the offset of their anchor
        List<Integer> anchors = rail.busbars().stream().map(b -> anchorOffset(elements, b)).toList();
        boolean busbarsOk = true;
        for (int i = 1; i < anchors.size(); i++) {
            busbarsOk &= anchors.get(i - 1) <= anchors.get(i);
        }
        if (elementsOk && blocksOk && busbarsOk) {
            return rail;
        }
        return new Rail(rail.id(), rail.spacingTenths(), elements,
                blocksOk ? rail.terminalBlocks()
                        : rail.terminalBlocks().stream().sorted(Comparator.comparingInt(TerminalBlock::offsetModules))
                                .toList(),
                busbarsOk ? rail.busbars()
                        : rail.busbars().stream().sorted(Comparator.comparingInt(b -> anchorOffset(elements, b)))
                                .toList());
    }

    private static int anchorOffset(List<Element> elements, Busbar busbar) {
        for (Element e : elements) {
            if (e.id().equals(busbar.firstElementId())) {
                return e.offsetModules();
            }
        }
        return Integer.MAX_VALUE;
    }

    static List<TerminalBlock> sortedRow(List<TerminalBlock> row) {
        return sortedByOffset(row) ? row
                : row.stream().sorted(Comparator.comparingInt(TerminalBlock::offsetModules)).toList();
    }

    // ---- lookups ----

    static int railIndexOf(PanelContent c, String id) {
        for (int i = 0; i < c.rails().size(); i++) {
            if (c.rails().get(i).id().equals(id)) {
                return i;
            }
        }
        throw reject(Rejection.NOT_FOUND, id);
    }

    record ElementAt(int railIndex, Rail rail, int index, Element element) {
    }

    static ElementAt elementAt(PanelContent c, String id) {
        for (int r = 0; r < c.rails().size(); r++) {
            Rail rail = c.rails().get(r);
            for (int i = 0; i < rail.elements().size(); i++) {
                if (rail.elements().get(i).id().equals(id)) {
                    return new ElementAt(r, rail, i, rail.elements().get(i));
                }
            }
        }
        throw reject(Rejection.NOT_FOUND, id);
    }

    // ---- ids, text and range checks ----

    static Set<String> allIds(PanelContent c) {
        Set<String> ids = new HashSet<>();
        for (InputCable cable : c.inputCables()) {
            ids.add(cable.id());
            cable.wires().forEach(w -> ids.add(w.id()));
        }
        for (OutputCable cable : c.outputCables()) {
            ids.add(cable.id());
            cable.wires().forEach(w -> ids.add(w.id()));
        }
        for (Row row : Row.values()) {
            c.row(row).forEach(b -> ids.add(b.id()));
        }
        for (Rail r : c.rails()) {
            ids.add(r.id());
            r.elements().forEach(e -> ids.add(e.id()));
            r.terminalBlocks().forEach(b -> ids.add(b.id()));
            r.busbars().forEach(b -> ids.add(b.id()));
        }
        c.wires().forEach(w -> ids.add(w.id()));
        return ids;
    }

    static void requireFreeIds(PanelContent c, List<String> ids) {
        Set<String> taken = allIds(c);
        Set<String> seen = new HashSet<>();
        for (String id : ids) {
            if (taken.contains(id) || !seen.add(id)) {
                throw reject(Rejection.DUPLICATE_ID, id);
            }
        }
    }

    static void requireFreeId(PanelContent c, String id) {
        requireFreeIds(c, List.of(id));
    }

    /** Text limits count Unicode code points. */
    static void requireText(String value, int max) {
        if (value.codePointCount(0, value.length()) > max) {
            throw reject(Rejection.INVALID, "text longer than " + max);
        }
    }

    /** Rejects content whose drawing would exceed the coordinate range (e.g. huge rail spacing). */
    static void requireDrawingInRange(PanelContent c) {
        Layout layout = PanelLayout.compute(c);
        if (layout.height() > Limits.MAX_COORD_U || layout.width() > Limits.MAX_COORD_U) {
            throw reject(Rejection.LIMIT, "coordinates");
        }
    }

    // ---- cascades ----

    /** Removes every wire with an endpoint matching {@code attached}; reports the count. */
    static Done dropWires(PanelContent c, Predicate<Endpoint> attached) {
        List<Wire> wires = c.wires().stream().filter(w -> !attached.test(w.start()) && !attached.test(w.end()))
                .toList();
        if (wires.size() == c.wires().size()) {
            return Done.of(c);
        }
        return new Done(withWires(c, wires), c.wires().size() - wires.size(), false);
    }

    /** Route repair after a layout change: {@code before} is the content the command started from. */
    static Done settle(PanelContent before, PanelContent after, int removedWires) {
        return new Done(Routes.repairRoutes(before, after), removedWires, false);
    }

    static Predicate<Endpoint> onItems(Set<String> ids) {
        return e -> switch (e) {
            case Endpoint.PoleTerminal p -> ids.contains(p.elementId());
            case Endpoint.BlockTerminal t -> ids.contains(t.terminalBlockId());
            case Endpoint.BusbarFeed f -> ids.contains(f.busbarId());
            case Endpoint.CableWireRef w -> false;
        };
    }

    static Predicate<Endpoint> onCableWires(Set<String> ids) {
        return e -> e instanceof Endpoint.CableWireRef w && ids.contains(w.cableWireId());
    }

    static int totalBends(PanelContent c) {
        return c.wires().stream().mapToInt(w -> w.bends().size()).sum();
    }
}
