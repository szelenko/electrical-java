package app.electrical.app.editor;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/** A labelled select of the properties panel; a pick runs {@code onPick} once and the shown value follows the model. */
final class Choice<T> extends VBox {

    private final ComboBox<T> box = new ComboBox<>();
    private T shown;
    private boolean silent;

    Choice(String label, List<T> items, Function<T, String> text, Consumer<T> onPick) {
        this(label, items, text, v -> Optional.empty(), onPick);
    }

    /** @param disabled a reason when an item cannot be picked (shown after its name) */
    Choice(String label, List<T> items, Function<T, String> text, Function<T, Optional<String>> disabled,
           Consumer<T> onPick) {
        super(2);
        Label title = new Label(label);
        title.getStyleClass().add("field-label");
        box.getItems().setAll(items);
        box.setMaxWidth(Double.MAX_VALUE);
        box.setConverter(new StringConverter<>() {
            @Override
            public String toString(T value) {
                return value == null ? "" : text.apply(value);
            }

            @Override
            public T fromString(String s) {
                return null;
            }
        });
        box.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setDisable(false);
                    return;
                }
                Optional<String> reason = disabled.apply(item);
                setText(reason.map(r -> text.apply(item) + " — " + r).orElse(text.apply(item)));
                setDisable(reason.isPresent());
                setOpacity(reason.isPresent() ? 0.5 : 1);
            }
        });
        box.valueProperty().addListener((o, was, now) -> {
            if (silent || now == null) {
                return;
            }
            onPick.accept(now);
            set(shown);
        });
        getChildren().addAll(title, box);
    }

    /** Sets the model value without reporting a pick. */
    void set(T value) {
        shown = value;
        silent = true;
        box.setValue(value);
        silent = false;
    }

    void lock(boolean disabled) {
        box.setDisable(disabled);
    }

    /** Refreshes the item texts (the list of disabled items follows the model). */
    void refreshItems() {
        List<T> items = List.copyOf(box.getItems());
        silent = true;
        box.getItems().setAll(items);
        box.setValue(shown);
        silent = false;
    }
}
