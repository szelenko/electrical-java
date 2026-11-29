package app.electrical.app.panels;

import app.electrical.app.i18n.Messages;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.storage.BrokenPanel;
import java.util.function.Consumer;
import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignC;
import org.kordamp.ikonli.materialdesign2.MaterialDesignD;
import org.kordamp.ikonli.materialdesign2.MaterialDesignP;

/** The list of active panels: create, open, rename, duplicate, move to trash; pages of 30, newest update first. */
public final class PanelListScreen implements Screen {

    private final Messages messages;
    private final PanelsModel model;
    private final Consumer<String> openPanel;
    private final VBox root = new VBox(12);
    private final VBox rows = new VBox(6);
    private final InvalidationListener refresh = o -> render();

    public PanelListScreen(Messages messages, PanelsModel model, Consumer<String> openPanel) {
        this.messages = messages;
        this.model = model;
        this.openPanel = openPanel;
        root.setPadding(new Insets(16));
        root.setId("panelListScreen");

        Label title = new Label(messages.get("panels.myPanels"));
        title.getStyleClass().add("title-2");
        title.setId("panelListTitle");
        Button create = new Button(messages.get("panels.home.create"), new FontIcon(MaterialDesignP.PLUS));
        create.setId("createButton");
        create.getStyleClass().add("accent");
        create.setOnAction(e -> askName(messages.get("panels.home.create"), messages.get("panels.home.nameLabel"),
                messages.get("panels.home.createSubmit"), "",
                (name, ok, fail) -> model.create(name, saved -> {
                    ok.accept(saved);
                    openPanel.accept(saved.id());
                }, fail)));
        create.disableProperty().bind(model.loadedProperty().not());

        ScrollPane scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        scroll.setId("panelListScroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        root.getChildren().addAll(title, create, scroll);

        model.listingProperty().addListener(refresh);
        model.pageProperty().addListener(refresh);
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
        model.pageProperty().removeListener(refresh);
        model.loadedProperty().removeListener(refresh);
        model.busyProperty().removeListener(refresh);
        model.errorProperty().removeListener(refresh);
    }

    private void render() {
        rows.getChildren().clear();
        if (model.errorProperty().get() != null) {
            rows.getChildren().add(errorLabel(StoreErrors.describe(messages, model.errorProperty().get())));
        }
        if (!model.loadedProperty().get()) {
            rows.getChildren().add(new Label(messages.get("common.loading")));
            return;
        }
        var items = model.activeOnPage();
        if (items.isEmpty() && model.errorProperty().get() == null) {
            Label empty = new Label(messages.get("panels.home.empty"));
            empty.setId("emptyMessage");
            rows.getChildren().add(empty);
        }
        for (StoredPanel panel : items) {
            rows.getChildren().add(row(panel));
        }
        rows.getChildren().add(new Pager(messages, model.pageProperty().get(), model.pages(), model::showPage));
        var broken = model.listingProperty().get().broken();
        if (!broken.isEmpty()) {
            rows.getChildren().add(brokenSection(broken));
        }
    }

    private Node row(StoredPanel panel) {
        Hyperlink name = new Hyperlink(panel.name());
        name.setOnAction(e -> openPanel.accept(panel.id()));
        name.getStyleClass().add("panel-name");
        Label updated = new Label(messages.get("panels.home.updated", "date",
                messages.dateTime(panel.metadata().updatedAt())));
        updated.getStyleClass().add("muted");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button rename = iconButton(messages.get("common.rename"), new FontIcon(MaterialDesignP.PENCIL), "renameButton");
        rename.setOnAction(e -> askName(messages.get("common.rename"), messages.get("panels.newName"),
                messages.get("common.save"), panel.name(),
                (value, ok, fail) -> model.rename(panel.id(), value, ok, fail)));
        Button duplicate = iconButton(messages.get("panels.duplicate"), new FontIcon(MaterialDesignC.CONTENT_COPY),
                "duplicateButton");
        duplicate.setOnAction(e -> askName(messages.get("panels.duplicateTitle"), messages.get("panels.home.nameLabel"),
                messages.get("panels.duplicate"), messages.get("panels.duplicateName", "name", panel.name()),
                (value, ok, fail) -> model.duplicate(panel.id(), value, ok, fail)));
        Button trash = iconButton(messages.get("common.delete"), new FontIcon(MaterialDesignD.DELETE), "trashButton");
        trash.setOnAction(e -> {
            if (Confirm.ask(messages, root.getScene().getWindow(),
                    messages.get("panels.moveToTrashConfirm", "name", panel.name()), messages.get("common.delete"))) {
                model.moveToTrash(panel.id());
            }
        });
        rename.disableProperty().bind(model.busyProperty());
        duplicate.disableProperty().bind(model.busyProperty());
        trash.disableProperty().bind(model.busyProperty());

        HBox row = new HBox(12, name, updated, spacer, rename, duplicate, trash);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("panel-row");
        return row;
    }

    private Node brokenSection(java.util.List<BrokenPanel> broken) {
        Label heading = new Label(messages.get("panels.home.broken"));
        heading.getStyleClass().add("title-4");
        Label hint = new Label(messages.get("panels.home.brokenHint"));
        hint.getStyleClass().add("muted");
        hint.setWrapText(true);
        VBox box = new VBox(4, heading, hint);
        box.setId("brokenSection");
        box.setPadding(new Insets(16, 0, 0, 0));
        for (BrokenPanel file : broken) {
            Label line = new Label(file.fileName() + " — " + StoreErrors.unreadable(messages, file.reason()));
            line.getStyleClass().add("error-text");
            line.setWrapText(true);
            box.getChildren().add(line);
        }
        return box;
    }

    private void askName(String title, String label, String submit, String initial, NameDialog.Action action) {
        new NameDialog(messages, root.getScene().getWindow(), title, label, submit, initial, action).showAndWait();
    }

    static Button iconButton(String text, FontIcon icon, String id) {
        Button button = new Button(text, icon);
        button.setId(id);
        return button;
    }

    static Label errorLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("error-text");
        label.setWrapText(true);
        label.setId("errorMessage");
        return label;
    }
}
