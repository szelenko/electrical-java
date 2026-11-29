package app.electrical.app.editor;

import java.util.function.Consumer;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;

/**
 * A text or number input that holds a local draft and commits once per edit session (Enter or focus loss), never per
 * keystroke (the web {@code CommitField}). After a commit the draft is reset to the model value, so a rejected value
 * reverts; Escape reverts without committing. The counter counts Unicode code points against the limit.
 */
final class CommitField extends VBox {

    private final TextField field = new TextField();
    private final Label counter = new Label();
    private final Consumer<String> onCommit;
    private final int maxLength;
    private Consumer<Runnable> focusGuard = Runnable::run;
    private String value = "";

    /** @param maxLength limit in code points, or 0 for none (no counter) */
    CommitField(String label, int maxLength, Consumer<String> onCommit) {
        super(2);
        this.onCommit = onCommit;
        this.maxLength = maxLength;
        Label title = new Label(label);
        title.getStyleClass().add("field-label");
        field.setPromptText(label);
        getChildren().add(title);
        getChildren().add(field);
        if (maxLength > 0) {
            counter.getStyleClass().add("muted");
            getChildren().add(counter);
        }
        field.focusedProperty().addListener((o, was, now) -> {
            if (!now) {
                focusGuard.accept(this::commit);
            }
        });
        field.setOnAction(e -> commit());
        field.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                field.setText(value);
                e.consume();
            }
        });
        field.textProperty().addListener((o, was, now) -> updateCounter());
        updateCounter();
    }

    private void updateCounter() {
        if (maxLength <= 0) {
            return;
        }
        int n = field.getText().codePointCount(0, field.getText().length());
        counter.setText(n + "/" + maxLength);
        counter.getStyleClass().remove("error-text");
        if (n > maxLength) {
            counter.getStyleClass().add("error-text");
        }
    }

    private void commit() {
        if (field.getText().equals(value)) {
            return;
        }
        onCommit.accept(field.getText());
        // a rejected value reverts; an accepted one was pushed back by the refresh
        field.setText(value);
    }

    /** Sets the model value (resets the draft). */
    void set(String model) {
        value = model;
        field.setText(model);
    }

    /** Runs the commit of a focus loss through {@code guard} (the item may have been deleted meanwhile). */
    void guardFocusLoss(Consumer<Runnable> guard) {
        focusGuard = guard;
    }

    void lock(boolean disabled) {
        field.setDisable(disabled);
    }

    /** Commits a pending edit (the form goes away). */
    void flush() {
        commit();
    }
}
