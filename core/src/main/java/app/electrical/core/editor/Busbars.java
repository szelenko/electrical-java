package app.electrical.core.editor;

import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarCoverage;
import app.electrical.core.model.Device;
import app.electrical.core.model.Element;
import app.electrical.core.model.Limits;
import app.electrical.core.model.Rail;
import app.electrical.core.model.RailItem;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Busbar queries the editor commands need (the covered set, how far a busbar can reach). */
public final class Busbars {

    /** The anchor and the following rail items, at most {@code count} (clamped to the items the rail has). */
    public record Cover(List<RailItem> items) {
        public Cover {
            items = List.copyOf(items);
        }

        /** The devices among the covered items (an ATS, an accessory or a terminal block in the way is skipped). */
        public List<Device> devices() {
            List<Device> devices = new ArrayList<>();
            for (RailItem item : items) {
                if (item instanceof Device d) {
                    devices.add(d);
                }
            }
            return devices;
        }

        public boolean contains(String elementId) {
            return items.stream().anyMatch(i -> i instanceof Element && i.id().equals(elementId));
        }
    }

    /** A busbar with its cover. */
    public record Covering(Busbar busbar, Cover cover) {
    }

    private Busbars() {
    }

    /** The covered set of a busbar; empty when its anchor is not an element of the rail. */
    public static Optional<Cover> cover(Busbar busbar, List<RailItem> items) {
        int a = -1;
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) instanceof Element e && e.id().equals(busbar.firstElementId())) {
                a = i;
                break;
            }
        }
        if (a < 0) {
            return Optional.empty();
        }
        List<RailItem> covered = new ArrayList<>();
        for (int k = 0; k < busbar.count() && a + k < items.size(); k++) {
            covered.add(items.get(a + k));
        }
        return Optional.of(new Cover(covered));
    }

    /** Ids of the devices covered by the busbars of the rail, optionally leaving one busbar out. */
    static Set<String> coveredDeviceIds(Rail rail, String ignoreBusbarId, List<RailItem> items) {
        Set<String> ids = new HashSet<>();
        for (Busbar busbar : rail.busbars()) {
            if (busbar.id().equals(ignoreBusbarId)) {
                continue;
            }
            cover(busbar, items).ifPresent(c -> c.devices().forEach(d -> ids.add(d.id())));
        }
        return ids;
    }

    /**
     * How many devices a busbar anchored at {@code anchorId} can cover: the anchor plus the adjacent devices to its
     * right that have the same {@code sidesSwapped} and are not covered by another busbar (0 when the anchor is not
     * a free device).
     */
    public static int maxCount(Rail rail, String anchorId) {
        return maxCount(rail, anchorId, null);
    }

    /** Same, leaving the busbar {@code ignoreBusbarId} (the one being changed) out of the "covered" set. */
    public static int maxCount(Rail rail, String anchorId, String ignoreBusbarId) {
        List<RailItem> items = BusbarCoverage.railItems(rail);
        int a = -1;
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id().equals(anchorId)) {
                a = i;
                break;
            }
        }
        if (a < 0 || !(items.get(a) instanceof Device anchor) || anchor.hasCoil()) {
            return 0;
        }
        Set<String> taken = coveredDeviceIds(rail, ignoreBusbarId, items);
        if (taken.contains(anchorId)) {
            return 0;
        }
        int n = 1;
        while (n < Limits.MAX_BUSBAR_COUNT) {
            if (a + n >= items.size()) {
                break;
            }
            RailItem next = items.get(a + n);
            RailItem prev = items.get(a + n - 1);
            if (!(next instanceof Device d)
                    || d.hasCoil()
                    || d.sidesSwapped() != anchor.sidesSwapped()
                    || next.offsetModules() != prev.offsetModules() + prev.widthModules()
                    || taken.contains(next.id())) {
                break;
            }
            n++;
        }
        return n;
    }

    /** The busbar whose covered set contains the element, with its cover. */
    public static Optional<Covering> covering(Rail rail, String elementId) {
        List<RailItem> items = BusbarCoverage.railItems(rail);
        for (Busbar busbar : rail.busbars()) {
            Optional<Cover> cover = cover(busbar, items);
            if (cover.isPresent() && cover.get().contains(elementId)) {
                return Optional.of(new Covering(busbar, cover.get()));
            }
        }
        return Optional.empty();
    }
}
