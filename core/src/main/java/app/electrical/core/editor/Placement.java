package app.electrical.core.editor;

import static app.electrical.core.geometry.Geometry.ELEMENT_H;
import static app.electrical.core.geometry.Geometry.MODULE;
import static app.electrical.core.geometry.Geometry.ROW_BLOCK_H;

import app.electrical.core.geometry.Layout;
import app.electrical.core.geometry.RailBox;
import app.electrical.core.model.Accessory;
import app.electrical.core.model.BusbarCoverage;
import app.electrical.core.model.Ats;
import app.electrical.core.model.Device;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Element;
import app.electrical.core.model.Limits;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.RailItem;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/** Placement of elements and terminal blocks: snapping, fit, overlap, width rules, free-slot search. */
public final class Placement {

    private Placement() {
    }

    /** The most poles of a coil device of {@code width} is {@link Limits#maxCoilPolesForWidth(int)}. */
    static boolean coilPolesFit(int poleCount, int widthModules) {
        return poleCount >= 1 && poleCount <= Limits.maxCoilPolesForWidth(widthModules);
    }

    static int minWidthForPoles(int poleCount) {
        return Math.max(1, (poleCount + Limits.MAX_POLES_PER_MODULE - 1) / Limits.MAX_POLES_PER_MODULE);
    }

    /** Rightmost occupied module end of the rail (0 when empty). */
    public static int rightmostEnd(Rail rail) {
        int end = 0;
        for (Element e : rail.elements()) {
            end = Math.max(end, e.offsetModules() + e.widthModules());
        }
        for (TerminalBlock b : rail.terminalBlocks()) {
            end = Math.max(end, b.offsetModules() + b.widthModules());
        }
        return end;
    }

    private static Optional<Rejection> railFit(List<RailItem> items, int railWidth, String ignoreId, int offset,
            int width) {
        if (width < 1) {
            return Optional.of(Rejection.INVALID_SIZE);
        }
        if (offset < 0) {
            return Optional.of(Rejection.NEGATIVE_OFFSET);
        }
        if ((long) offset + width > railWidth) {
            return Optional.of(Rejection.OUT_OF_RAIL);
        }
        for (RailItem item : items) {
            if (item.id().equals(ignoreId)) {
                continue;
            }
            if (offset < item.offsetModules() + item.widthModules() && item.offsetModules() < offset + width) {
                return Optional.of(Rejection.OVERLAP);
            }
        }
        return Optional.empty();
    }

    private static List<RailItem> items(Rail rail) {
        return BusbarCoverage.railItems(rail);
    }

    /** Checks that an item of {@code width} modules fits at {@code offset} on the rail. */
    public static Optional<Rejection> checkPlacement(Rail rail, int railWidth, int offset, int width) {
        return railFit(items(rail), railWidth, null, offset, width);
    }

    /** Same, ignoring the item {@code ignoreId} itself (the item being moved or resized). */
    public static Optional<Rejection> checkPlacement(Rail rail, int railWidth, String ignoreId, int offset,
            int width) {
        return railFit(items(rail), railWidth, ignoreId, offset, width);
    }

    /** Snaps a drawing x (tenths of mm) to a whole module offset on a rail (half up, not clamped). */
    public static int snapOffset(Layout layout, int xU) {
        return Math.floorDiv(2 * (xU - layout.railsLeft()) + MODULE, 2 * MODULE);
    }

    /** Nearest valid offset to {@code wanted} for an item of {@code width}, empty when nothing fits. */
    public static OptionalInt nearestFreeOffset(Rail rail, int railWidth, String ignoreId, int wanted, int width) {
        List<RailItem> items = items(rail);
        int best = -1;
        boolean found = false;
        for (int o = 0; o + width <= railWidth; o++) {
            if (railFit(items, railWidth, ignoreId, o, width).isPresent()) {
                continue;
            }
            if (!found || Math.abs(o - wanted) < Math.abs(best - wanted)) {
                best = o;
                found = true;
            }
        }
        return found ? OptionalInt.of(best) : OptionalInt.empty();
    }

    /** First free offset (from the left) for a new item of {@code width}, empty when none. */
    public static OptionalInt firstFreeOffset(Rail rail, int railWidth, int width) {
        List<RailItem> items = items(rail);
        for (int o = 0; o + width <= railWidth; o++) {
            if (railFit(items, railWidth, null, o, width).isEmpty()) {
                return OptionalInt.of(o);
            }
        }
        return OptionalInt.empty();
    }

    /** Index of the rail whose band (element height around its centre line) contains {@code yU}. */
    public static OptionalInt railAtY(Layout layout, int yU) {
        for (RailBox r : layout.rails()) {
            if (yU >= r.cy() - ELEMENT_H / 2 && yU <= r.cy() + ELEMENT_H / 2) {
                return OptionalInt.of(r.index());
            }
        }
        return OptionalInt.empty();
    }

    /**
     * New width of an element: a device not below {@code ceil(poles / 4)} (coil: {@code ceil((poles + 1) / 4)}), an ATS
     * not below 2, an accessory at least 1; it must fit.
     */
    public static Optional<Rejection> checkElementWidth(Rail rail, int railWidth, Element element, int width,
            int poleCount, boolean coil) {
        if (width < 1) {
            return Optional.of(Rejection.INVALID_SIZE);
        }
        switch (element) {
            case Ats ats -> {
                if (width < Limits.ATS_MIN_WIDTH) {
                    return Optional.of(Rejection.TOO_NARROW_FOR_ATS);
                }
            }
            case Device device -> {
                if (coil) {
                    if (poleCount > Limits.maxCoilPolesForWidth(width)) {
                        return Optional.of(Rejection.TOO_NARROW_FOR_COIL);
                    }
                } else if (poleCount > Limits.maxPolesForWidth(width) || width < minWidthForPoles(poleCount)) {
                    return Optional.of(Rejection.TOO_NARROW_FOR_POLES);
                }
            }
            case Accessory accessory -> {
            }
        }
        return railFit(items(rail), railWidth, element.id(), element.offsetModules(), width);
    }

    /**
     * Why a device cannot change to {@code style}: a coil style needs {@code poles + 1 <= 4 * width} and a free spot
     * outside every busbar. Other changes are always allowed.
     */
    public static Optional<Rejection> styleChangeProblem(Rail rail, Device device, DeviceStyle style) {
        if (!style.hasCoil() || device.style().hasCoil()) {
            return Optional.empty();
        }
        if (!coilPolesFit(device.poles().size(), device.widthModules())) {
            return Optional.of(Rejection.TOO_NARROW_FOR_COIL);
        }
        return Busbars.covering(rail, device.id()).isPresent()
                ? Optional.of(Rejection.COIL_UNDER_BUSBAR) : Optional.empty();
    }

    // ---- terminal rows ----

    private static Optional<Rejection> rowFit(List<TerminalBlock> row, int capacity, String ignoreId, int offset,
            int width) {
        if (width < 1) {
            return Optional.of(Rejection.INVALID_SIZE);
        }
        if (offset < 0) {
            return Optional.of(Rejection.NEGATIVE_OFFSET);
        }
        if ((long) offset + width > capacity) {
            return Optional.of(Rejection.OUT_OF_ROW);
        }
        for (TerminalBlock b : row) {
            if (b.id().equals(ignoreId)) {
                continue;
            }
            if (offset < b.offsetModules() + b.widthModules() && b.offsetModules() < offset + width) {
                return Optional.of(Rejection.OVERLAP);
            }
        }
        return Optional.empty();
    }

    /** Checks that a row block of {@code width} modules fits at {@code offset} (capacity = the rail width). */
    public static Optional<Rejection> checkRowPlacement(List<TerminalBlock> row, int capacity, int offset, int width) {
        return rowFit(row, capacity, null, offset, width);
    }

    /** Same, ignoring the block {@code ignoreId}. */
    public static Optional<Rejection> checkRowPlacement(List<TerminalBlock> row, int capacity, String ignoreId,
            int offset, int width) {
        return rowFit(row, capacity, ignoreId, offset, width);
    }

    /** First free offset for a new row block of {@code width}, empty when none. */
    public static OptionalInt firstFreeRowOffset(List<TerminalBlock> row, int capacity, int width) {
        for (int o = 0; o + width <= capacity; o++) {
            if (rowFit(row, capacity, null, o, width).isEmpty()) {
                return OptionalInt.of(o);
            }
        }
        return OptionalInt.empty();
    }

    /** The terminal row whose band contains {@code yU}. */
    public static Optional<Row> inRowBand(Layout layout, int yU) {
        if (yU >= layout.topRowY() && yU <= layout.topRowY() + ROW_BLOCK_H) {
            return Optional.of(Row.TOP);
        }
        if (yU >= layout.bottomRowY() && yU <= layout.bottomRowY() + ROW_BLOCK_H) {
            return Optional.of(Row.BOTTOM);
        }
        return Optional.empty();
    }

    /** Nearest valid offset to {@code wanted} for a row block of {@code width}, empty when nothing fits. */
    public static OptionalInt nearestFreeRowOffset(List<TerminalBlock> row, int capacity, String ignoreId, int wanted,
            int width) {
        int best = -1;
        boolean found = false;
        for (int o = 0; o + width <= capacity; o++) {
            if (rowFit(row, capacity, ignoreId, o, width).isPresent()) {
                continue;
            }
            if (!found || Math.abs(o - wanted) < Math.abs(best - wanted)) {
                best = o;
                found = true;
            }
        }
        return found ? OptionalInt.of(best) : OptionalInt.empty();
    }

    /** New panel-wide rail width: 1..60, not below the rightmost item end of any rail or of either terminal row. */
    public static Optional<Rejection> checkRailWidth(PanelContent content, int width) {
        if (width < Limits.MIN_RAIL_WIDTH || width > Limits.MAX_RAIL_WIDTH) {
            return Optional.of(Rejection.INVALID_SIZE);
        }
        for (Rail rail : content.rails()) {
            if (width < rightmostEnd(rail)) {
                return Optional.of(Rejection.RAIL_TOO_NARROW);
            }
        }
        for (Row row : Row.values()) {
            for (TerminalBlock b : content.row(row)) {
                if (b.offsetModules() + b.widthModules() > width) {
                    return Optional.of(Rejection.ROW_OVERFLOW);
                }
            }
        }
        return Optional.empty();
    }
}
