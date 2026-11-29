package app.electrical.core.geometry;

import app.electrical.core.model.Busbar;
import app.electrical.core.model.Element;
import app.electrical.core.model.RailItem;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The items a busbar is drawn over: the anchor and the next {@code count - 1} rail items, clamped to the items the
 * rail has (a busbar is drawn even when it is invalid), and the phase texts.
 */
final class BusbarCover {

    private final List<RailItem> items;

    private BusbarCover(List<RailItem> items) {
        this.items = items;
    }

    /** The cover of {@code busbar}; empty when its anchor is not an element of the rail. */
    static Optional<BusbarCover> of(Busbar busbar, List<RailItem> railItems) {
        int anchor = -1;
        for (int i = 0; i < railItems.size(); i++) {
            if (railItems.get(i) instanceof Element e && e.id().equals(busbar.firstElementId())) {
                anchor = i;
                break;
            }
        }
        if (anchor < 0) {
            return Optional.empty();
        }
        List<RailItem> covered = new ArrayList<>();
        for (int k = 0; k < busbar.count() && anchor + k < railItems.size(); k++) {
            covered.add(railItems.get(anchor + k));
        }
        return Optional.of(new BusbarCover(covered));
    }

    List<RailItem> items() {
        return items;
    }

    RailItem last() {
        return items.get(items.size() - 1);
    }

    /** The label drawn at a pole input: {@code L1} / {@code L2} / {@code L3} / {@code N}, or an en dash when unjoined. */
    static String feedLabel(int feed) {
        return switch (feed) {
            case 0 -> "L1";
            case 2 -> "L2";
            case 3 -> "L3";
            case 1 -> "N";
            default -> "–";
        };
    }
}
