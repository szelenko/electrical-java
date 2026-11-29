package app.electrical.core.storage;

import app.electrical.core.model.StoredPanel;
import app.electrical.core.shortcircuit.ShortCircuit;
import java.util.List;

/** A saved panel and the short circuits found in it (saving with short circuits is allowed: a warning). */
public record SaveResult(StoredPanel panel, List<ShortCircuit> shortCircuits) {

    public SaveResult {
        shortCircuits = List.copyOf(shortCircuits);
    }
}
