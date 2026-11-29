package app.electrical.app.editor;

import java.math.BigDecimal;
import java.util.OptionalInt;
import java.util.function.Consumer;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;

/** Small builders and number parsing shared by the property forms. */
final class FormKit {

    private FormKit() {
    }

    /** A check box that reports a user change once and then shows the model value again. */
    static final class Check extends CheckBox {
        private boolean shown;
        private boolean silent;

        Check(String label, Consumer<Boolean> onToggle) {
            super(label);
            selectedProperty().addListener((o, was, now) -> {
                if (!silent) {
                    onToggle.accept(now);
                    set(shown);
                }
            });
        }

        void set(boolean value) {
            shown = value;
            silent = true;
            setSelected(value);
            silent = false;
        }
    }

    static Button button(String text, Runnable action) {
        Button button = new Button(text);
        button.setOnAction(e -> action.run());
        return button;
    }

    static Label hint(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.getStyleClass().add("muted");
        return label;
    }

    /** A whole number typed by the user (comma or dot accepted); an invalid text is reported as a rejection. */
    static OptionalInt integer(EditorModel model, String text) {
        try {
            return OptionalInt.of(new BigDecimal(text.trim().replace(',', '.')).intValueExact());
        } catch (NumberFormatException | ArithmeticException e) {
            model.say(model.messages().get("editor.rejection.invalid"), true);
            return OptionalInt.empty();
        }
    }

    /** A decimal typed by the user as a fixed-scale integer ({@code 230.5} with scale 1 gives 2305). */
    static OptionalInt scaled(EditorModel model, String text, int scale) {
        try {
            return OptionalInt.of(new BigDecimal(text.trim().replace(',', '.')).movePointRight(scale).intValueExact());
        } catch (NumberFormatException | ArithmeticException e) {
            model.say(model.messages().get("editor.rejection.invalid"), true);
            return OptionalInt.empty();
        }
    }

    /** A fixed-scale integer as a plain decimal without trailing zeros. */
    static String decimal(int scaled, int scale) {
        return BigDecimal.valueOf(scaled, scale).stripTrailingZeros().toPlainString();
    }
}
