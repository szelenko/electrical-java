package app.electrical.core.geometry;

import static app.electrical.core.geometry.Geometry.BUSBAR_H;
import static app.electrical.core.geometry.Geometry.CABLE_BOX_H;
import static app.electrical.core.geometry.Geometry.CABLE_GAP;
import static app.electrical.core.geometry.Geometry.CABLE_LINE_GAP;
import static app.electrical.core.geometry.Geometry.CABLE_PAD;
import static app.electrical.core.geometry.Geometry.CABLE_PITCH;
import static app.electrical.core.geometry.Geometry.CABLE_ROW_GAP;
import static app.electrical.core.geometry.Geometry.ELEMENT_H;
import static app.electrical.core.geometry.Geometry.IO_GAP;
import static app.electrical.core.geometry.Geometry.MARGIN;
import static app.electrical.core.geometry.Geometry.MODULE;
import static app.electrical.core.geometry.Geometry.RAIL_H;
import static app.electrical.core.geometry.Geometry.ROW_BLOCK_H;
import static app.electrical.core.geometry.Geometry.SHEET_INSET;
import static app.electrical.core.geometry.Geometry.bandDepth;
import static app.electrical.core.geometry.Geometry.cableBoxLength;

import app.electrical.core.model.Accessory;
import app.electrical.core.model.Ats;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarCoverage;
import app.electrical.core.model.BusbarPhases;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.Device;
import app.electrical.core.model.Element;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.OutputLoad;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Phases;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Rail;
import app.electrical.core.model.RailItem;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Computes the {@link Layout} of a panel (panel-domain "Drawing geometry", drawing layout version 2): cable boxes on
 * lines with output wrapping, rails, element / block / busbar boxes and both terminal rows.
 */
public final class PanelLayout {

    /** Busbar feed x offsets from the anchor's left edge, by type and feed role. */
    private static final Map<BusbarType, Map<Integer, Integer>> FEED_X = Map.of(
            BusbarType.L, Map.of(0, 30),
            BusbarType.LN, Map.of(0, 30, 1, 90),
            BusbarType.L3, Map.of(0, 30, 2, 80, 3, 130),
            BusbarType.L3N, Map.of(0, 30, 2, 80, 3, 130, 1, 180));

    private PanelLayout() {
    }

    // ---- cable placement ----

    private record CableItem(String id, CableKind kind, int index, CableIcon icon, String label, List<CableWire> wires) {
        int length() {
            return cableBoxLength(wires.size());
        }
    }

    /** A box slot on a side: the cable, its line (0 = outermost) and its along-side coordinate. */
    private static final class Slot {
        final CableItem item;
        final int line;
        int a;

        Slot(CableItem item, int line, int a) {
            this.item = item;
            this.line = line;
            this.a = a;
        }
    }

    private record SidePlan(List<Slot> slots, int lines) {
    }

    private static List<CableItem> cablesOnSide(PanelContent content, CableSide side) {
        List<CableItem> items = new ArrayList<>();
        if (content.inputCableSide() == side) {
            for (int i = 0; i < content.inputCables().size(); i++) {
                var cable = content.inputCables().get(i);
                items.add(new CableItem(cable.id(), CableKind.INPUT, i, CableIcon.FLASH, cable.label(), cable.wires()));
            }
        }
        if (content.outputCableSide() == side) {
            for (int i = 0; i < content.outputCables().size(); i++) {
                OutputCable cable = content.outputCables().get(i);
                CableIcon icon = cable.load() == OutputLoad.LIGHTING
                        ? CableIcon.LIGHTING : CableIcon.SOCKET;
                items.add(new CableItem(cable.id(), CableKind.OUTPUT, i, icon, cable.label(), cable.wires()));
            }
        }
        return items;
    }

    /** Left/right column: inputs on line 0 from the sheet inset, outputs fill the span and wrap inwards. */
    private static SidePlan planColumn(List<CableItem> items, int spanStart, int spanEnd) {
        List<Slot> slots = new ArrayList<>();
        int inputsEnd = SHEET_INSET - CABLE_GAP;
        int inputs = 0;
        int pos = SHEET_INSET;
        for (CableItem item : items) {
            if (item.kind() != CableKind.INPUT) {
                continue;
            }
            slots.add(new Slot(item, 0, pos));
            inputsEnd = pos + item.length();
            pos = inputsEnd + CABLE_GAP;
            inputs++;
        }
        int line = 0;
        int cursor = inputs > 0 ? Math.max(inputsEnd + CABLE_GAP, spanStart) : spanStart;
        boolean lineHasBox = inputs > 0;
        for (CableItem item : items) {
            if (item.kind() != CableKind.OUTPUT) {
                continue;
            }
            int len = item.length();
            if (cursor + len > spanEnd && lineHasBox) {
                line++;
                cursor = spanStart;
            }
            slots.add(new Slot(item, line, cursor));
            cursor += len + CABLE_GAP;
            lineHasBox = true;
        }
        int lines = items.isEmpty() ? 0 : Math.max(line + 1, inputs > 0 ? 1 : 0);
        return new SidePlan(slots, lines);
    }

    /** Top/bottom side: inputs wrap at the input limit, outputs use the zone after them and are right-aligned on a shared side. */
    private static SidePlan planRow(List<CableItem> items, int spanStart, int spanLen, int inputLimit) {
        List<Slot> slots = new ArrayList<>();
        int spanEnd = spanStart + spanLen;
        int inputLines = 0;
        int inputsEnd = 0;
        int line = 0;
        int pos = SHEET_INSET;
        boolean lineHasInput = false;
        for (CableItem item : items) {
            if (item.kind() != CableKind.INPUT) {
                continue;
            }
            int len = item.length();
            if (pos + len > inputLimit && lineHasInput) {
                line++;
                pos = SHEET_INSET;
            }
            slots.add(new Slot(item, line, pos));
            inputsEnd = Math.max(inputsEnd, pos + len);
            pos += len + CABLE_GAP;
            lineHasInput = true;
            inputLines = line + 1;
        }
        int zoneStart = inputLines > 0 ? Math.max(spanStart, inputsEnd + IO_GAP) : spanStart;
        int outputLines = 0;
        line = 0;
        int cursor = zoneStart;
        boolean lineHasOutput = false;
        for (CableItem item : items) {
            if (item.kind() != CableKind.OUTPUT) {
                continue;
            }
            int len = item.length();
            if (cursor + len > spanEnd && lineHasOutput) {
                line++;
                cursor = zoneStart;
            }
            slots.add(new Slot(item, line, cursor));
            cursor += len + CABLE_GAP;
            lineHasOutput = true;
            outputLines = line + 1;
        }
        if (inputLines > 0) {
            Map<Integer, Integer> ends = new LinkedHashMap<>();
            for (Slot slot : slots) {
                if (slot.item.kind() == CableKind.OUTPUT) {
                    ends.put(slot.line, slot.a + slot.item.length());
                }
            }
            for (Slot slot : slots) {
                if (slot.item.kind() == CableKind.OUTPUT) {
                    int shift = spanEnd - ends.get(slot.line);
                    if (shift > 0) {
                        slot.a += shift;
                    }
                }
            }
        }
        return new SidePlan(slots, Math.max(inputLines, outputLines));
    }

    private static CableBox makeCableBox(Slot slot, CableSide side, int x, int y, Map<String, CableWireSpot> spots) {
        CableItem item = slot.item;
        boolean horizontal = side == CableSide.TOP || side == CableSide.BOTTOM;
        int len = item.length();
        int edgeX = side == CableSide.LEFT ? x + CABLE_BOX_H : x;
        int edgeY = side == CableSide.TOP ? y + CABLE_BOX_H : y;
        List<CableBox.WirePoint> wires = new ArrayList<>();
        for (int i = 0; i < item.wires().size(); i++) {
            CableWire wire = item.wires().get(i);
            int along = CABLE_PAD + CABLE_PITCH * i + CABLE_PITCH / 2;
            Pt pt = horizontal ? new Pt(x + along, edgeY) : new Pt(edgeX, y + along);
            wires.add(new CableBox.WirePoint(wire.id(), wire.colour(), pt));
            spots.put(wire.id(), new CableWireSpot(pt, item.kind(), side, item.id()));
        }
        return new CableBox(item.id(), item.kind(), side, item.index(), slot.line, item.icon(), item.label(), x, y,
                horizontal ? len : CABLE_BOX_H, horizontal ? CABLE_BOX_H : len, wires);
    }

    // ---- rails and bodies ----

    /** Terminal counts and roles of an element. */
    private record Counts(ElementBox.Kind kind, int poleCount, int outputCount, boolean coil,
                          Optional<TerminalRoles> roles) {
    }

    private static Counts countsOf(Element element) {
        return switch (element) {
            case Ats ats -> new Counts(ElementBox.Kind.ATS, Ats.inputCount(ats.phases()), Ats.outputCount(ats.phases()),
                    false, Optional.of(TerminalRoles.ats(ats.phases() == Phases.THREE)));
            case Device device -> new Counts(ElementBox.Kind.DEVICE, device.poles().size(), device.poles().size(),
                    device.hasCoil(), Optional.empty());
            case Accessory accessory -> {
                var terminals = accessory.type().terminals(accessory.phases());
                yield new Counts(ElementBox.Kind.ACCESSORY, terminals.input().size(), terminals.output().size(), false,
                        Optional.of(new TerminalRoles(terminals.input(), terminals.output())));
            }
        };
    }

    private static int railsAreaHeight(PanelContent content) {
        if (content.rails().isEmpty()) {
            return ELEMENT_H;
        }
        int sum = 0;
        for (Rail rail : content.rails()) {
            sum += rail.spacingTenths();
        }
        return sum + ELEMENT_H / 2;
    }

    private static final class Bodies {
        final List<RailBox> rails = new ArrayList<>();
        final Map<String, ElementBox> elements = new LinkedHashMap<>();
        final Map<String, BlockBox> blocks = new LinkedHashMap<>();
        final Map<String, BusbarBox> busbars = new LinkedHashMap<>();
        Integer lastBottom;
    }

    private static Bodies buildRailBodies(PanelContent content, int railsLeft, int railsTop) {
        Bodies bodies = new Bodies();
        int railW = content.railWidthModules();
        int cy = railsTop;
        for (int index = 0; index < content.rails().size(); index++) {
            Rail rail = content.rails().get(index);
            cy += rail.spacingTenths();
            bodies.rails.add(new RailBox(rail.id(), index, cy, railsLeft, cy - RAIL_H / 2, railW * MODULE, RAIL_H));
            for (Element e : rail.elements()) {
                Counts counts = countsOf(e);
                bodies.elements.put(e.id(), new ElementBox(e.id(), rail.id(), index,
                        railsLeft + e.offsetModules() * MODULE, cy - ELEMENT_H / 2, e.widthModules() * MODULE, ELEMENT_H,
                        counts.kind(), counts.poleCount(), counts.outputCount(), counts.coil(), counts.roles(),
                        e.sidesSwapped()));
            }
            for (TerminalBlock b : rail.terminalBlocks()) {
                bodies.blocks.put(b.id(), new BlockBox(b.id(), Optional.of(rail.id()), Optional.empty(),
                        railsLeft + b.offsetModules() * MODULE, cy - ELEMENT_H / 2, MODULE, ELEMENT_H,
                        b.terminalCount(), 1));
            }
        }
        for (int index = 0; index < content.rails().size(); index++) {
            Rail rail = content.rails().get(index);
            if (rail.busbars().isEmpty()) {
                continue;
            }
            List<RailItem> items = BusbarCoverage.railItems(rail);
            for (Busbar busbar : rail.busbars()) {
                var cover = BusbarCover.of(busbar, items);
                ElementBox anchor = bodies.elements.get(busbar.firstElementId());
                if (cover.isEmpty() || cover.get().items().isEmpty() || anchor == null || anchor.railIndex() != index) {
                    continue;
                }
                bodies.busbars.put(busbar.id(), busbarBox(busbar, rail, index, cover.get(), items, anchor,
                        railsLeft, bodies.elements));
            }
        }
        if (!bodies.rails.isEmpty()) {
            bodies.lastBottom = bodies.rails.get(bodies.rails.size() - 1).cy() + ELEMENT_H / 2;
        }
        return bodies;
    }

    private static BusbarBox busbarBox(Busbar busbar, Rail rail, int index, BusbarCover cover, List<RailItem> railItems,
                                       ElementBox anchor, int railsLeft, Map<String, ElementBox> elements) {
        RailItem last = cover.last();
        boolean swapped = anchor.sidesSwapped();
        int edge = swapped ? anchor.y() + anchor.h() : anchor.y();
        int outer = swapped ? edge + BUSBAR_H : edge - BUSBAR_H;
        Map<Integer, Pt> feeds = new LinkedHashMap<>();
        Map<Integer, Integer> feedX = FEED_X.get(busbar.type());
        for (int role : busbar.type().feeds()) {
            feeds.put(role, new Pt(anchor.x() + feedX.get(role), outer));
        }
        List<BusbarBox.PoleLabel> labels = new ArrayList<>();
        for (var phases : BusbarPhases.assign(busbar.type(), BusbarCoverage.walk(railItems, busbar).devices())) {
            ElementBox box = elements.get(phases.device().id());
            if (box == null) {
                continue;
            }
            for (int pole = 0; pole < phases.feeds().size(); pole++) {
                Optional<Terminals.Slot> spot = Terminals.slot(box, PoleSide.INPUT, pole);
                if (spot.isPresent()) {
                    labels.add(new BusbarBox.PoleLabel(
                            Geometry.terminalX(box.x(), box.widthModules(), spot.get().slot(), spot.get().slots()),
                            BusbarCover.feedLabel(phases.feeds().get(pole))));
                }
            }
        }
        return new BusbarBox(busbar.id(), rail.id(), index, busbar.type(), busbar.colour(), anchor.x(),
                swapped ? edge : outer,
                railsLeft + (last.offsetModules() + last.widthModules()) * MODULE - anchor.x(), BUSBAR_H, swapped,
                feeds, labels, swapped ? Direction.DOWN : Direction.UP, cover.items().size());
    }

    // ---- the whole layout ----

    /** The layout of {@code content}. */
    public static Layout compute(PanelContent content) {
        Map<String, CableWireSpot> cableWires = new LinkedHashMap<>();
        int railW = content.railWidthModules();
        int railsW = railW * MODULE;
        List<CableItem> top = cablesOnSide(content, CableSide.TOP);
        List<CableItem> bottom = cablesOnSide(content, CableSide.BOTTOM);
        List<CableItem> left = cablesOnSide(content, CableSide.LEFT);
        List<CableItem> right = cablesOnSide(content, CableSide.RIGHT);
        int areaH = railsAreaHeight(content);

        int sharedRailsTop = MARGIN + ROW_BLOCK_H + CABLE_ROW_GAP;
        int earlyStart = top.isEmpty() ? SHEET_INSET : sharedRailsTop;
        int earlyEnd = sharedRailsTop + areaH;
        int leftCount = planColumn(left, earlyStart, earlyEnd).lines();
        int railsLeft = margin(content, CableSide.LEFT) + (leftCount > 0 ? bandDepth(leftCount) + CABLE_ROW_GAP : 0);
        int railsRight = railsLeft + railsW;
        int rightDepth = bandDepth(planColumn(right, earlyStart, earlyEnd).lines());
        int sheetW0 = railsRight + (right.isEmpty() ? 0 : CABLE_ROW_GAP + rightDepth) + margin(content, CableSide.RIGHT);
        int inputLimit = sheetW0 / 2;

        SidePlan topPlan = planRow(top, railsLeft, railsW, inputLimit);
        int topDepth = bandDepth(topPlan.lines());
        List<CableBox> topBoxes = new ArrayList<>();
        for (Slot s : topPlan.slots()) {
            topBoxes.add(makeCableBox(s, CableSide.TOP, s.a,
                    margin(content, CableSide.TOP) + s.line * (CABLE_BOX_H + CABLE_LINE_GAP), cableWires));
        }
        int topRowY = margin(content, CableSide.TOP) + (top.isEmpty() ? 0 : topDepth + CABLE_ROW_GAP);
        int railsTop = topRowY + ROW_BLOCK_H + CABLE_ROW_GAP;

        int colStart = top.isEmpty() ? SHEET_INSET : railsTop;
        int colEnd = railsTop + areaH;
        SidePlan leftPlan = planColumn(left, colStart, colEnd);
        List<CableBox> leftBoxes = new ArrayList<>();
        for (Slot s : leftPlan.slots()) {
            leftBoxes.add(makeCableBox(s, CableSide.LEFT,
                    margin(content, CableSide.LEFT) + s.line * (CABLE_BOX_H + CABLE_LINE_GAP), s.a, cableWires));
        }
        SidePlan rightPlan = planColumn(right, colStart, colEnd);
        List<CableBox> rightBoxes = new ArrayList<>();
        for (Slot s : rightPlan.slots()) {
            rightBoxes.add(makeCableBox(s, CableSide.RIGHT,
                    railsRight + CABLE_ROW_GAP + rightDepth - CABLE_BOX_H - s.line * (CABLE_BOX_H + CABLE_LINE_GAP),
                    s.a, cableWires));
        }

        Bodies bodies = buildRailBodies(content, railsLeft, railsTop);
        int sideBottom = Math.max(bodies.lastBottom != null ? bodies.lastBottom : railsTop,
                Math.max(colBottom(leftBoxes, railsTop), colBottom(rightBoxes, railsTop)));

        int bottomRowY = sideBottom + CABLE_ROW_GAP;
        int bandTop = bottomRowY + ROW_BLOCK_H + CABLE_ROW_GAP;
        SidePlan bottomPlan = planRow(bottom, railsLeft, railsW, inputLimit);
        int bottomDepth = bandDepth(bottomPlan.lines());
        List<CableBox> bottomBoxes = new ArrayList<>();
        for (Slot s : bottomPlan.slots()) {
            bottomBoxes.add(makeCableBox(s, CableSide.BOTTOM, s.a,
                    bandTop + bottomDepth - CABLE_BOX_H - s.line * (CABLE_BOX_H + CABLE_LINE_GAP), cableWires));
        }

        addRowBlocks(content, bodies.blocks, railsLeft, topRowY, bottomRowY);

        List<CableBox> all = new ArrayList<>();
        all.addAll(topBoxes);
        all.addAll(leftBoxes);
        all.addAll(rightBoxes);
        all.addAll(bottomBoxes);
        int bandRight = 0;
        for (CableBox b : topBoxes) {
            bandRight = Math.max(bandRight, b.x() + b.w());
        }
        for (CableBox b : bottomBoxes) {
            bandRight = Math.max(bandRight, b.x() + b.w());
        }
        int width = Math.max(sheetW0, bandRight + margin(content, CableSide.RIGHT));
        int height = bottom.isEmpty() ? bottomRowY + ROW_BLOCK_H + MARGIN
                : bandTop + bottomDepth + margin(content, CableSide.BOTTOM);
        return new Layout(railsLeft, topRowY, railsTop, railW, bandTop, bottomRowY, width, height, all, bodies.rails,
                bodies.elements, bodies.blocks, bodies.busbars, cableWires);
    }

    private static int margin(PanelContent content, CableSide side) {
        return content.inputCableSide() == side ? SHEET_INSET : MARGIN;
    }

    private static int colBottom(List<CableBox> boxes, int railsTop) {
        int bottom = boxes.isEmpty() ? railsTop : 0;
        for (CableBox b : boxes) {
            bottom = Math.max(bottom, b.y() + b.h());
        }
        return bottom;
    }

    private static void addRowBlocks(PanelContent content, Map<String, BlockBox> blocks, int railsLeft, int topRowY,
                                     int bottomRowY) {
        for (Row row : Row.values()) {
            int y = row == Row.TOP ? topRowY : bottomRowY;
            for (TerminalBlock b : content.row(row)) {
                blocks.put(b.id(), new BlockBox(b.id(), Optional.empty(), Optional.of(row),
                        railsLeft + b.offsetModules() * MODULE, y, b.widthModules() * MODULE, ROW_BLOCK_H,
                        b.terminalCount(), b.widthModules()));
            }
        }
    }
}
