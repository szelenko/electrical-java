package app.electrical.app.panels;

import app.electrical.app.i18n.Messages;
import app.electrical.core.model.StoredPanel;
import java.util.function.Consumer;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * Asks for a panel name (create, rename, duplicate). The action runs off the FX thread; a failure (name conflict,
 * name violations) is shown under the field and the dialog stays open, a success closes it.
 */
public final class NameDialog extends Dialog<Void> {

    /** Performs the operation for the entered name; exactly one of the callbacks is called on the FX thread. */
    @FunctionalInterface
    public interface Action {
        void submit(String name, Consumer<StoredPanel> onSuccess, Consumer<Throwable> onFailure);
    }

    public NameDialog(Messages messages, Window owner, String title, String label, String submitLabel, String initial,
               Action action) {
        initOwner(owner);
        setTitle(title);
        ButtonType submit = new ButtonType(submitLabel, ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType(messages.get("common.cancel"), ButtonData.CANCEL_CLOSE);
        getDialogPane().getButtonTypes().addAll(submit, cancel);

        TextField field = new TextField(initial);
        field.setId("nameField");
        NameForm.limitLength(field);
        field.setPrefColumnCount(32);
        Label error = new Label();
        error.setId("nameError");
        error.getStyleClass().add("error-text");
        error.setWrapText(true);
        error.setVisible(false);
        error.setManaged(false);
        VBox content = new VBox(8, new Label(label), field, error);
        getDialogPane().setContent(content);

        Node submitButton = getDialogPane().lookupButton(submit);
        submitButton.setId("nameSubmit");
        submitButton.addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            error.setVisible(false);
            error.setManaged(false);
            submitButton.setDisable(true);
            action.submit(field.getText(), saved -> close(), failure -> {
                submitButton.setDisable(false);
                error.setText(StoreErrors.describe(messages, failure));
                error.setVisible(true);
                error.setManaged(true);
                getDialogPane().getScene().getWindow().sizeToScene();
            });
        });
        setOnShown(e -> {
            field.requestFocus();
            field.selectAll();
        });
    }
}
