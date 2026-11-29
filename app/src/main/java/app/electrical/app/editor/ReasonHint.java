package app.electrical.app.editor;

import javafx.scene.Node;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;

/**
 * Wraps a control so its tooltip (the reason a disabled control is unavailable) shows: a disabled node gets no mouse
 * events, so the one tooltip lives on the wrapper. The tooltip object is reused; only its text changes.
 */
final class ReasonHint extends StackPane {

    private final Tooltip tooltip = new Tooltip();
    private boolean installed;

    ReasonHint(Node control) {
        super(control);
        setPickOnBounds(true);
    }

    /** Sets the text of the tooltip; null or empty removes it. */
    void set(String text) {
        boolean has = text != null && !text.isEmpty();
        if (has) {
            tooltip.setText(text);
        }
        if (has != installed) {
            if (has) {
                Tooltip.install(this, tooltip);
            } else {
                Tooltip.uninstall(this, tooltip);
            }
            installed = has;
        }
    }
}
