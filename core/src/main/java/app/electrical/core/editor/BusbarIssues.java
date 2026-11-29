package app.electrical.core.editor;

import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarCoverage;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.Device;
import app.electrical.core.model.Element;
import app.electrical.core.model.Limits;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.RailItem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Busbar problems found live from the content (the web {@code busbarIssues}), and the non-blocking unjoined-neutral
 * warning of an {@code L3} busbar.
 */
public final class BusbarIssues {

    /** The kind of a problem; {@link #key()} is the suffix of the message {@code editor.busbarIssue.<key>}. */
    public enum Kind {
        COUNT("count"), ANCHOR_MISSING("anchorMissing"), ANCHOR_ATS("anchorAts"), ANCHOR_COIL("anchorCoil"),
        TOO_FEW("tooFew"), NOT_DEVICE("notDevice"), GAP("gap"), COIL_DEVICE("coilDevice"), MIXED_SWAP("mixedSwap"),
        OVERLAP("overlap");

        private final String key;

        Kind(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }
    }

    private BusbarIssues() {
    }

    /**
     * The problems of every busbar of the content computed directly (the web {@code busbarIssues} /
     * {@code invalidBusbarIds}): the coverage of a rail is walked even when the rail has overlap or fit violations, so
     * the live highlight and the busbar form never go stale. Only busbars with a problem are in the map.
     */
    public static Map<String, List<Kind>> live(PanelContent content) {
        Map<String, List<Kind>> out = new HashMap<>();
        for (Rail rail : content.rails()) {
            if (rail.busbars().isEmpty()) {
                continue;
            }
            List<RailItem> items = BusbarCoverage.railItems(rail);
            Set<String> covered = new HashSet<>();
            for (Busbar busbar : rail.busbars()) {
                List<Kind> kinds = issuesOf(rail, busbar, items, covered);
                if (!kinds.isEmpty()) {
                    out.put(busbar.id(), kinds);
                }
            }
        }
        return out;
    }

    private static List<Kind> issuesOf(Rail rail, Busbar busbar, List<RailItem> items, Set<String> covered) {
        List<Kind> kinds = new ArrayList<>();
        boolean countOk = busbar.count() >= Limits.MIN_BUSBAR_COUNT && busbar.count() <= Limits.MAX_BUSBAR_COUNT;
        if (!countOk) {
            kinds.add(Kind.COUNT);
        }
        Element anchor = null;
        for (Element element : rail.elements()) {
            if (element.id().equals(busbar.firstElementId())) {
                anchor = element;
                break;
            }
        }
        if (anchor == null) {
            kinds.add(Kind.ANCHOR_MISSING);
        } else if (!(anchor instanceof Device)) {
            kinds.add(Kind.ANCHOR_ATS);
        } else if (((Device) anchor).hasCoil()) {
            kinds.add(Kind.ANCHOR_COIL);
        }
        if (!(anchor instanceof Device device) || device.hasCoil() || !countOk) {
            return kinds;
        }
        BusbarCoverage.Result cover = BusbarCoverage.walk(items, busbar);
        switch (cover.reason()) {
            case TOO_FEW -> kinds.add(Kind.TOO_FEW);
            case FOREIGN_ITEM -> kinds.add(Kind.NOT_DEVICE);
            case GAP -> kinds.add(Kind.GAP);
            case COIL_DEVICE -> kinds.add(Kind.COIL_DEVICE);
            case MIXED_SIDES -> kinds.add(Kind.MIXED_SWAP);
            case NONE, ANCHOR_MISSING -> { }
        }
        // like the validator, only the valid prefix takes part in the clash check
        boolean clash = false;
        for (Device item : cover.devices()) {
            clash |= !covered.add(item.id());
        }
        if (clash) {
            kinds.add(Kind.OVERLAP);
        }
        return kinds;
    }

    /** Devices whose N pole stays unjoined on an {@code L3} busbar (a warning, not a violation). */
    public static int unjoinedNeutrals(Rail rail, Busbar busbar) {
        if (busbar.type() != BusbarType.L3) {
            return 0;
        }
        BusbarCoverage.Result cover = BusbarCoverage.walk(BusbarCoverage.railItems(rail), busbar);
        int n = 0;
        for (Device d : cover.devices()) {
            if (d.poles().size() == 2 || d.poles().size() == 4) {
                n++;
            }
        }
        return n;
    }
}
