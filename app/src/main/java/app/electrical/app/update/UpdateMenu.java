package app.electrical.app.update;

import app.electrical.app.i18n.Messages;
import javafx.beans.property.BooleanProperty;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignU;

/** The updates menu of the top bar: "Check for updates" and the switch of the automatic check. */
public final class UpdateMenu extends MenuButton {

    public UpdateMenu(Messages messages, UpdateFlow flow, BooleanProperty autoCheck) {
        super(messages.get("update.menu"), new FontIcon(MaterialDesignU.UPDATE));
        setId("updateMenu");
        getStyleClass().add("flat");
        MenuItem check = new MenuItem(messages.get("update.check"));
        check.setId("updateCheck");
        check.setOnAction(e -> flow.checkManually());
        // no second check while one is running or an update is being installed
        check.disableProperty().bind(flow.busyProperty());
        CheckMenuItem automatic = new CheckMenuItem(messages.get("update.auto"));
        automatic.setId("updateAuto");
        automatic.selectedProperty().bindBidirectional(autoCheck);
        getItems().addAll(check, automatic);
    }
}
