package app.electrical.core.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Walks the items of a rail from a busbar's anchor and returns the covered devices (the longest valid
 * prefix) and the first problem found. Shared by validation and the short-circuit check.
 */
public final class BusbarCoverage {

    /** What stopped the walk; {@link #NONE} when the busbar is valid. */
    public enum Reason {
        NONE, ANCHOR_MISSING, TOO_FEW, FOREIGN_ITEM, GAP, COIL_DEVICE, MIXED_SIDES
    }

    /**
     * @param devices covered devices in offset order: consecutive devices without a coil and without a gap from the
     *                anchor on (mixed {@code sidesSwapped} does not shorten the list)
     */
    public record Result(List<Device> devices, Reason reason) {
        public Result {
            devices = List.copyOf(devices);
        }
    }

    private BusbarCoverage() {
    }

    /** Elements and terminal blocks of the rail in offset order (stable: elements first for equal offsets). */
    public static List<RailItem> railItems(Rail rail) {
        List<RailItem> items = new ArrayList<>(rail.elements().size() + rail.terminalBlocks().size());
        items.addAll(rail.elements());
        items.addAll(rail.terminalBlocks());
        items.sort(Comparator.comparingInt(RailItem::offsetModules));
        return items;
    }

    /** Walk for {@code busbar} over {@code items} (see {@link #railItems(Rail)}). */
    public static Result walk(List<RailItem> items, Busbar busbar) {
        int start = -1;
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) instanceof Element element && element.id().equals(busbar.firstElementId())) {
                start = i;
                break;
            }
        }
        if (start < 0 || !(items.get(start) instanceof Device)) {
            return new Result(List.of(), Reason.ANCHOR_MISSING);
        }
        List<Device> devices = new ArrayList<>();
        Reason reason = Reason.NONE;
        Device previous = null;
        for (int i = 0; i < busbar.count(); i++) {
            if (start + i >= items.size()) {
                reason = Reason.TOO_FEW;
                break;
            }
            if (!(items.get(start + i) instanceof Device item)) {
                reason = Reason.FOREIGN_ITEM;
                break;
            }
            if (previous != null && item.offsetModules() != previous.offsetModules() + previous.widthModules()) {
                reason = Reason.GAP;
                break;
            }
            if (item.hasCoil()) {
                reason = Reason.COIL_DEVICE;
                break;
            }
            devices.add(item);
            previous = item;
        }
        if (reason == Reason.NONE && !devices.isEmpty()) {
            boolean swapped = devices.get(0).sidesSwapped();
            if (devices.stream().anyMatch(d -> d.sidesSwapped() != swapped)) {
                reason = Reason.MIXED_SIDES;
            }
        }
        return new Result(devices, reason);
    }
}
