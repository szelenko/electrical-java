package app.electrical.core.geometry;

import app.electrical.core.model.Row;
import java.util.function.IntFunction;

/**
 * The localised texts the drawing contains; the core never looks up a language.
 *
 * @param inputCable  caption of an input cable box by its number (1-based), e.g. "In 1"
 * @param outputCable caption of an output cable box by its number
 */
public record Captions(IntFunction<String> inputCable, IntFunction<String> outputCable, String rowTop,
                       String rowBottom, String atsName, String atsSourceA, String atsSourceB) {

    public String row(Row row) {
        return row == Row.TOP ? rowTop : rowBottom;
    }
}
