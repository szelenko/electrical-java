package app.electrical.core.geometry;

import app.electrical.core.model.Row;
import java.util.Optional;

/**
 * A terminal block on a rail (vertical, {@code railId} set) or in a terminal row (horizontal, {@code row} set).
 */
public record BlockBox(
        String id,
        Optional<String> railId,
        Optional<Row> row,
        int x,
        int y,
        int w,
        int h,
        int terminalCount,
        int widthModules) {

    public boolean onRail() {
        return railId.isPresent();
    }
}
