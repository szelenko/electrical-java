package app.electrical.app.editor;

import app.electrical.core.model.InputCable;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.PanelContent;
import app.electrical.core.summary.Describer;
import app.electrical.core.summary.Translate;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Hover texts of the cable boxes, like the web's {@code editor.canvas.cableTooltip}: the full caption and label (the
 * drawn ones may be cut) and a detail line.
 */
final class CableTooltips {

    /** Joins the caption and the label in the head of a tooltip. */
    private static final String HEAD_SEPARATOR = " · ";

    private CableTooltips() {
    }

    /** The tooltip of every cable by cable id. */
    static Map<String, String> of(Translate messages, PanelContent content) {
        Map<String, String> tooltips = new HashMap<>();
        for (int i = 0; i < content.inputCables().size(); i++) {
            InputCable cable = content.inputCables().get(i);
            String rating = messages.get("domain.units.rating",
                    "v", Describer.decimal(cable.voltageTenths(), 1),
                    "f", Describer.decimal(cable.frequencyHundredths(), 2),
                    "s", Describer.decimal(cable.crossSectionHundredths(), 2));
            tooltips.put(cable.id(), tooltip(messages, messages.get("editor.canvas.inputCaption", "n", i + 1),
                    cable.label(), messages.get("editor.canvas.inputCableTitle", "rating", rating)));
        }
        for (int i = 0; i < content.outputCables().size(); i++) {
            OutputCable cable = content.outputCables().get(i);
            String detail = cable.description().isEmpty() ? messages.get("editor.canvas.outputCableTitle")
                    : messages.get("editor.canvas.outputCableTitleDescribed", "description", cable.description());
            tooltips.put(cable.id(), tooltip(messages, messages.get("editor.canvas.outputCaption", "n", i + 1),
                    cable.label(), detail));
        }
        return tooltips;
    }

    private static String tooltip(Translate messages, String caption, String label, String detail) {
        String head = Stream.of(caption, label).filter(part -> !part.isEmpty())
                .collect(Collectors.joining(HEAD_SEPARATOR));
        return messages.get("editor.canvas.cableTooltip", "head", head, "detail", detail);
    }
}
