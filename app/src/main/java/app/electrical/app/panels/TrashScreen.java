package app.electrical.app.panels;

import app.electrical.app.i18n.Messages;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.storage.PanelStoreException;
import javafx.beans.InvalidationListener;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignD;
import org.kordamp.ikonli.materialdesign2.MaterialDesignP;

/** The trash: restore, rename and delete permanently (with confirmation); newest first. */
public final class TrashScreen implements Screen {

    private final Messages messages;
    private final PanelsModel model;
    private final VBox root = new VBox(12);
    private final VBox rows = new VBox(6);
    private final InvalidationListener refresh = o -> render();

    public TrashScreen(Messages messages, PanelsModel model) {
        this.messages = messages;
        this.model = model;
        root.setPadding(new Insets(16));
        root.setId("trashScreen");
        Label title = new Label(messages.get("panels.trash.title"));
        title.getStyleClass().add("title-2");
        ScrollPane scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        Button emptyTrash = new Button(messages.get("panels.trash.empty.button"),
                new FontIcon(MaterialDesignD.DELETE_SWEEP));
        emptyTrash.setId("emptyTrashButton");
        emptyTrash.setOnAction(e -> emptyTrash());
        emptyTrash.disableProperty().bind(model.loadedProperty().not().or(model.busyProperty())
                .or(Bindings.createBooleanBinding(() -> model.listingProperty().get().trashed().isEmpty(),
                        model.listingProperty())));
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(12, title, spacer, emptyTrash);
        header.setAlignment(Pos.CENTER_LEFT);
        root.getChildren().addAll(header, scroll);

        model.listingProperty().addListener(refresh);
        model.trashPageProperty().addListener(refresh);
        model.loadedProperty().addListener(refresh);
        model.busyProperty().addListener(refresh);
        model.errorProperty().addListener(refresh);
        render();
    }

    @Override
    public Node node() {
        return root;
    }

    @Override
    public void dispose() {
        model.listingProperty().removeListener(refresh);
        model.trashPageProperty().removeListener(refresh);
        model.loadedProperty().removeListener(refresh);
        model.busyProperty().removeListener(refresh);
        model.errorProperty().removeListener(refresh);
    }

    private void render() {
        rows.getChildren().clear();
        Throwable error = model.errorProperty().get();
        if (error != null) {
            String text = StoreErrors.describe(messages, error);
            if (error instanceof PanelStoreException e && e.kind() == PanelStoreException.Kind.NAME_CONFLICT) {
                text += " " + messages.get("panels.trash.renameHint");
            }
            rows.getChildren().add(PanelListScreen.errorLabel(text));
        }
        if (!model.loadedProperty().get()) {
            rows.getChildren().add(new Label(messages.get("common.loading")));
            return;
        }
        var items = model.trashedOnPage();
        if (items.isEmpty() && error == null) {
            Label empty = new Label(messages.get("panels.trash.empty"));
            empty.setId("emptyMessage");
            rows.getChildren().add(empty);
        }
        for (StoredPanel panel : items) {
            rows.getChildren().add(row(panel));
        }
        rows.getChildren().add(new Pager(messages, model.trashPageProperty().get(), model.trashPages(),
                model::showTrashPage));
    }

    /** Asks (Cancel is the default button) and deletes every panel in the trash permanently. */
    private void emptyTrash() {
        int count = model.listingProperty().get().trashed().size();
        ButtonType delete = new ButtonType(messages.get("panels.trash.empty.confirmAction"), ButtonBar.ButtonData.OTHER);
        ButtonType cancel = new ButtonType(messages.get("common.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, messages.get("panels.trash.empty.confirm", "n", count),
                delete, cancel);
        alert.initOwner(root.getScene().getWindow());
        alert.setHeaderText(null);
        alert.setTitle(messages.get("app.title"));
        alert.getDialogPane().setId("emptyTrashDialog");
        ((Button) alert.getDialogPane().lookupButton(delete)).setDefaultButton(false);
        ((Button) alert.getDialogPane().lookupButton(cancel)).setDefaultButton(true);
        if (alert.showAndWait().filter(delete::equals).isPresent()) {
            model.emptyTrash();
        }
    }

    private Node row(StoredPanel panel) {
        Label name = new Label(panel.name());
        name.getStyleClass().add("panel-name");
        Label deleted = new Label(panel.metadata().trashedAt()
                .map(at -> messages.get("panels.trash.deleted", "date", messages.dateTime(at))).orElse(""));
        deleted.getStyleClass().add("muted");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button restore = PanelListScreen.iconButton(messages.get("panels.trash.restore"),
                new FontIcon(MaterialDesignD.DELETE_RESTORE), "restoreButton");
        restore.setOnAction(e -> model.restore(panel.id()));
        Button rename = PanelListScreen.iconButton(messages.get("common.rename"),
                new FontIcon(MaterialDesignP.PENCIL), "renameButton");
        rename.setOnAction(e -> new NameDialog(messages, root.getScene().getWindow(), messages.get("common.rename"),
                messages.get("panels.newName"), messages.get("common.save"), panel.name(),
                (value, ok, fail) -> model.rename(panel.id(), value, ok, fail)).showAndWait());
        Button forever = PanelListScreen.iconButton(messages.get("panels.trash.deleteForever"),
                new FontIcon(MaterialDesignD.DELETE_FOREVER), "deleteForeverButton");
        forever.setOnAction(e -> {
            if (Confirm.ask(messages, root.getScene().getWindow(),
                    messages.get("panels.trash.deleteForeverConfirm", "name", panel.name()),
                    messages.get("panels.trash.deleteForever"))) {
                model.deletePermanently(panel.id());
            }
        });
        restore.disableProperty().bind(model.busyProperty());
        rename.disableProperty().bind(model.busyProperty());
        forever.disableProperty().bind(model.busyProperty());

        HBox row = new HBox(12, name, deleted, spacer, restore, rename, forever);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("panel-row");
        return row;
    }
}
