package app.electrical.app.panels;

import app.electrical.app.i18n.Messages;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

/** A localised confirmation dialog. */
public final class Confirm {

    private Confirm() {
    }

    /** Shows {@code text} and returns whether the user chose {@code actionLabel}. */
    public static boolean ask(Messages messages, Window owner, String text, String actionLabel) {
        ButtonType action = new ButtonType(actionLabel, ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType(messages.get("common.cancel"), ButtonData.CANCEL_CLOSE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, text, action, cancel);
        alert.initOwner(owner);
        alert.setHeaderText(null);
        alert.setTitle(messages.get("app.title"));
        alert.getDialogPane().setId("confirmDialog");
        return alert.showAndWait().filter(action::equals).isPresent();
    }
}
