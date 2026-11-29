package app.electrical.core.storage;

import app.electrical.core.model.StoredPanel;
import java.util.List;

/**
 * Everything in the data directory: active panels (most recently updated first), panels in the trash (most
 * recently trashed first; ties by id, descending) and files that could not be loaded (by file name).
 */
public record PanelListing(List<StoredPanel> active, List<StoredPanel> trashed, List<BrokenPanel> broken) {

    /** Page size of both lists (the same as the online edition). */
    public static final int PAGE_SIZE = 30;

    public PanelListing {
        active = List.copyOf(active);
        trashed = List.copyOf(trashed);
        broken = List.copyOf(broken);
    }
}
