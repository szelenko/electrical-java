package app.electrical.app.panels;

import app.electrical.app.i18n.Messages;
import app.electrical.core.model.Limits;
import app.electrical.core.model.StoredPanel;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * An inline panel-name form (the web {@code PanelNameForm}): a field, a submit and a cancel button. The action runs
 * off the FX thread; a failure (name conflict, name violations) is shown under the field and the form stays open, a
 * success calls {@code onDone}.
 */
public final class NameForm extends VBox {

    private final TextField field;

    /**
     * @param action   performs the operation for the entered name (see {@link NameDialog.Action})
     * @param onDone   called on the FX thread after a success
     * @param onCancel called when the user cancels
     */
    public NameForm(Messages messages, String initial, String submitLabel, NameDialog.Action action,
                    Consumer<StoredPanel> onDone, Runnable onCancel) {
        super(4);
        field = new TextField(initial);
        field.setId("renameField");
        limitLength(field);
        field.setPrefColumnCount(32);
        Button submit = new Button(submitLabel);
        submit.setId("renameSubmit");
        submit.getStyleClass().add("accent");
        Button cancel = new Button(messages.get("common.cancel"));
        cancel.setId("renameCancel");
        cancel.setOnAction(e -> onCancel.run());
        Label error = new Label();
        error.setId("renameError");
        error.getStyleClass().add("error-text");
        error.setWrapText(true);
        error.setVisible(false);
        error.setManaged(false);
        Runnable send = () -> {
            error.setVisible(false);
            error.setManaged(false);
            submit.setDisable(true);
            action.submit(field.getText(), saved -> {
                submit.setDisable(false);
                onDone.accept(saved);
            }, failure -> {
                submit.setDisable(false);
                error.setText(StoreErrors.describe(messages, failure));
                error.setVisible(true);
                error.setManaged(true);
            });
        };
        submit.setOnAction(e -> send.run());
        field.setOnAction(e -> send.run());
        HBox row = new HBox(8, field, submit, cancel);
        row.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(row, error);
    }

    /** Focuses the field with its text selected. */
    public void focusField() {
        field.requestFocus();
        field.selectAll();
    }

    /** At most the name length of the domain, counted in code points like the validator. */
    static void limitLength(TextField field) {
        field.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().codePointCount(0, change.getControlNewText().length())
                        > Limits.MAX_PANEL_NAME_LENGTH ? null : change));
    }
}
