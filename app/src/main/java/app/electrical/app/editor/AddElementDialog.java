package app.electrical.app.editor;

import app.electrical.app.i18n.Messages;
import app.electrical.app.settings.WindowSize;
import app.electrical.core.editor.Creation;
import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Phases;
import app.electrical.core.model.Row;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import javafx.beans.property.ObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * The add-element dialog (the web {@code AddElementDialog}): cards with a picture, a name and the creation defaults, in
 * groups, in 1-phase or 3-phase mode. A card with a reason is disabled and shows it. The dialog is resizable: the
 * cards reflow to the width (and scroll when they do not fit the height); the size set by the user is remembered
 * in the settings and restored within the visual bounds of the screen the dialog opens on.
 */
final class AddElementDialog extends Dialog<Void> {

    private enum Group { PROTECTION, SWITCHING, LOADS, TERMINALS }

    private record Card(String id, Group group, String name, String title, String detail, Supplier<Node> picture,
                        Optional<String> reason, Runnable add) {
    }

    private final EditorModel model;
    private final Messages m;
    private final Thumbnails thumbnails;
    private final VBox body = new VBox(12);

    /** The smallest outer size: the mode switch, one card and the close button stay visible. */
    private static final int MIN_WIDTH = 420;
    private static final int MIN_HEIGHT = 320;
    private static final double CARD_WIDTH = 150;
    private static final double CARD_HEIGHT = 215;
    private static final double CARD_PADDING = 8;
    private static final int REASON_LINES = 3;
    private static final double REASON_LINE_HEIGHT = 18;
    private static final double DEFAULT_VIEWPORT_WIDTH = 760;
    private static final double DEFAULT_VIEWPORT_HEIGHT = 560;
    /** Room left around the scroll pane in the outer window (title bar, borders, the button bar, paddings). */
    private static final double CHROME_WIDTH = 60;
    private static final double CHROME_HEIGHT = 140;

    AddElementDialog(EditorModel model, Window owner, ObjectProperty<WindowSize> remembered) {
        this.model = model;
        this.m = model.messages();
        this.thumbnails = new Thumbnails(m, model.paletteProperty().get());
        initOwner(owner);
        setTitle(m.get("editor.addDialog.title"));
        getDialogPane().getButtonTypes().add(new ButtonType(m.get("editor.addDialog.close"),
                ButtonBar.ButtonData.CANCEL_CLOSE));
        ScrollPane scroll = new ScrollPane(body);
        scroll.setFitToWidth(true);
        Rectangle2D screen = visualBounds(owner);
        // the minimum never exceeds a tiny screen
        int minWidth = (int) Math.min(MIN_WIDTH, screen.getWidth());
        int minHeight = (int) Math.min(MIN_HEIGHT, screen.getHeight());
        double scrollMinWidth = Math.max(0, minWidth - CHROME_WIDTH);
        double scrollMinHeight = Math.max(0, minHeight - CHROME_HEIGHT);
        scroll.setPrefViewportWidth(Math.max(scrollMinWidth, Math.min(DEFAULT_VIEWPORT_WIDTH, screen.getWidth() - CHROME_WIDTH)));
        scroll.setPrefViewportHeight(Math.max(scrollMinHeight, Math.min(DEFAULT_VIEWPORT_HEIGHT, screen.getHeight() - CHROME_HEIGHT)));
        // the scroll pane takes all the room the dialog gets
        scroll.setMinSize(scrollMinWidth, scrollMinHeight);
        getDialogPane().setContent(scroll);
        setResizable(true);
        WindowSize size = remembered.get().clampedTo(screen, minWidth, minHeight);
        if (size.isSet()) {
            setWidth(size.width());
            setHeight(size.height());
        }
        // the remembered size changes only when the user resized the dialog (and did not maximise it): compare with
        // the size it was shown at
        double[] shown = new double[2];
        Stage[] stage = new Stage[1];
        setOnShown(e -> {
            if (getDialogPane().getScene().getWindow() instanceof Stage shownStage) {
                stage[0] = shownStage;
                shownStage.setMinWidth(minWidth);
                shownStage.setMinHeight(minHeight);
                shown[0] = shownStage.getWidth();
                shown[1] = shownStage.getHeight();
            }
        });
        setOnHidden(e -> {
            WindowSize now = new WindowSize((int) Math.round(getWidth()), (int) Math.round(getHeight()));
            boolean maximized = stage[0] != null && stage[0].isMaximized();
            if (!maximized && now.isSet()
                    && (Math.abs(now.width() - shown[0]) >= 1 || Math.abs(now.height() - shown[1]) >= 1)) {
                remembered.set(now);
            }
        });
        build();
    }

    /** The visual bounds (without task bars) of the screen under the centre of the owner window; the primary screen without an owner. */
    private static Rectangle2D visualBounds(Window owner) {
        if (owner != null) {
            var screens = Screen.getScreensForRectangle(owner.getX() + owner.getWidth() / 2, owner.getY() + owner.getHeight() / 2, 1, 1);
            if (!screens.isEmpty()) {
                return screens.get(0).getVisualBounds();
            }
        }
        return Screen.getPrimary().getVisualBounds();
    }

    private void build() {
        body.getChildren().clear();
        body.setPadding(new Insets(4));
        ToggleGroup mode = new ToggleGroup();
        ToggleButton one = new ToggleButton(m.get("editor.addDialog.phase1"));
        ToggleButton three = new ToggleButton(m.get("editor.addDialog.phase3"));
        one.setId("phaseMode1");
        three.setId("phaseMode3");
        one.setToggleGroup(mode);
        three.setToggleGroup(mode);
        (model.phaseModeProperty().get() == 3 ? three : one).setSelected(true);
        mode.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null) {
                was.setSelected(true);
                return;
            }
            model.phaseModeProperty().set(now == three ? 3 : 1);
            build();
        });
        Label modeLabel = new Label(m.get("editor.addDialog.phaseMode"));
        body.getChildren().add(new HBox(8, modeLabel, one, three));
        List<Card> cards = cards();
        for (Group group : Group.values()) {
            Label heading = new Label(m.get("editor.addDialog.groups." + group.name().toLowerCase(Locale.ROOT)));
            heading.getStyleClass().add("title-4");
            FlowPane flow = new FlowPane(10, 10);
            flow.setRowValignment(javafx.geometry.VPos.TOP);
            flow.setAlignment(Pos.TOP_LEFT);
            for (Card card : cards) {
                if (card.group() == group) {
                    flow.getChildren().add(view(card));
                }
            }
            body.getChildren().addAll(heading, flow);
        }
    }

    /** A card is a button, so it is reachable and activated with the keyboard; a card with a reason is disabled. */
    private Node view(Card card) {
        VBox box = new VBox(4);
        box.setAlignment(Pos.TOP_CENTER);
        box.setPadding(new Insets(CARD_PADDING));
        box.setPrefWidth(CARD_WIDTH);
        box.setMinWidth(CARD_WIDTH);
        box.setMaxWidth(CARD_WIDTH);
        Label name = new Label(card.name());
        name.setStyle("-fx-font-weight: bold;");
        box.getChildren().addAll(card.picture().get(), name);
        if (card.detail() != null) {
            Label detail = new Label(card.detail());
            detail.getStyleClass().add("muted");
            box.getChildren().add(detail);
        }
        card.reason().ifPresent(reason -> {
            Label label = new Label(reason);
            label.setWrapText(true);
            label.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
            // wraps to the card's inner width, at most REASON_LINES lines (ellipsis); the full text is in the tooltip
            label.setMinWidth(CARD_WIDTH - 2 * CARD_PADDING);
            label.setPrefWidth(CARD_WIDTH - 2 * CARD_PADDING);
            label.setMaxWidth(CARD_WIDTH - 2 * CARD_PADDING);
            label.setMinHeight(REASON_LINES * REASON_LINE_HEIGHT);
            label.setPrefHeight(REASON_LINES * REASON_LINE_HEIGHT);
            label.setMaxHeight(REASON_LINES * REASON_LINE_HEIGHT);
            label.getStyleClass().add("error-text");
            box.getChildren().add(label);
        });
        Button button = new Button();
        button.setGraphic(box);
        button.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        button.getStyleClass().add("add-card");
        button.setId("add-" + card.id());
        // a fixed size: the card never stretches with its row or the scroll pane
        button.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        button.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        button.setPrefSize(CARD_WIDTH, CARD_HEIGHT);
        box.setPrefHeight(CARD_HEIGHT);
        box.setMinHeight(CARD_HEIGHT);
        box.setMaxHeight(CARD_HEIGHT);
        button.setStyle("-fx-background-color: transparent; -fx-padding: 0; -fx-border-color: -color-border-default; "
                + "-fx-border-radius: 6;");
        if (card.reason().isPresent()) {
            // the reason is written on the card itself (a disabled node shows no tooltip)
            button.setDisable(true);
            // a disabled node shows no tooltip, so the full reason is attached to an enabled wrapper
            StackPane wrapper = new StackPane(button);
            wrapper.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
            Tooltip.install(wrapper, new Tooltip(card.reason().get()));
            return wrapper;
        } else {
            button.setTooltip(new Tooltip(card.title()));
            button.setOnAction(e -> {
                card.add().run();
                setResult(null);
                close();
            });
        }
        return button;
    }

    private List<Card> cards() {
        Phases mode = model.phases();
        boolean three = mode == Phases.THREE;
        List<Card> cards = new ArrayList<>();
        cards.add(device("breaker", Group.PROTECTION, DeviceStyle.BREAKER, "breaker", "editor.toolbar.addBreakerTitle",
                EditorModel.Add.BREAKER));
        cards.add(device("rcd", Group.PROTECTION, DeviceStyle.RCD, "rcd", "editor.toolbar.addRcdTitle",
                EditorModel.Add.RCD));
        cards.add(device("rcbo", Group.PROTECTION, DeviceStyle.RCBO, "rcbo", "editor.toolbar.addRcboTitle",
                EditorModel.Add.RCBO));
        cards.add(device("voltage-relay", Group.PROTECTION, DeviceStyle.VOLTAGE_RELAY, "voltageRelay",
                "editor.toolbar.addVoltageRelayTitle", EditorModel.Add.VOLTAGE_RELAY));
        cards.add(accessory("spd", AccessoryType.SPD, "spd", "editor.toolbar.addSpdTitle", Group.PROTECTION,
                EditorModel.Add.SPD));
        cards.add(device("switch", Group.SWITCHING, DeviceStyle.SWITCH, "switch", "editor.toolbar.addSwitchTitle",
                EditorModel.Add.SWITCH));
        cards.add(device("contactor", Group.SWITCHING, DeviceStyle.CONTACTOR, "contactor",
                "editor.toolbar.addContactorTitle", EditorModel.Add.CONTACTOR));
        cards.add(device("impulse-relay", Group.SWITCHING, DeviceStyle.IMPULSE_RELAY, "impulseRelay",
                "editor.toolbar.addImpulseRelayTitle", EditorModel.Add.IMPULSE_RELAY));
        int atsWidth = Creation.atsDefaultWidth(mode);
        cards.add(new Card("ats", Group.SWITCHING, m.get("editor.addDialog.names.ats"),
                m.get("editor.toolbar.addAtsTitle"),
                three ? m.get("editor.addDialog.widthThreePhase", "n", atsWidth)
                        : m.get("editor.addDialog.width", "n", atsWidth),
                () -> thumbnails.ats(mode), model.reason(EditorModel.Add.ATS), model::addAts));
        cards.add(accessory("socket", AccessoryType.SOCKET, "socket", "editor.toolbar.addSocketTitle", Group.LOADS,
                EditorModel.Add.SOCKET));
        cards.add(accessory("lamp", AccessoryType.LAMP, "lamp", "editor.toolbar.addLampTitle", Group.LOADS,
                EditorModel.Add.LAMP));
        cards.add(new Card("block", Group.TERMINALS, m.get("editor.addDialog.names.block"),
                m.get("editor.toolbar.addBlockTitle"), m.get("editor.addDialog.width", "n", Creation.NEW_BLOCK_WIDTH),
                thumbnails::railBlock, model.reason(EditorModel.Add.BLOCK), model::addBlock));
        for (boolean neutral : new boolean[] {false, true}) {
            BusbarType type = Creation.busbarType(mode, neutral);
            String suffix = type.code();
            cards.add(new Card("busbar-" + suffix, Group.TERMINALS, m.get("editor.addDialog.names.busbar" + suffix),
                    m.get("editor.toolbar.addBusbar" + suffix + "Title"), null, () -> thumbnails.busbar(type),
                    model.reason(EditorModel.Add.BUSBAR), () -> model.addBusbar(type)));
        }
        for (Row row : Row.values()) {
            String cap = row == Row.TOP ? "Top" : "Bottom";
            cards.add(new Card("row-block-" + row.code(), Group.TERMINALS, m.get("editor.addDialog.names.rowBlock" + cap),
                    m.get("editor.toolbar.addRowBlock" + cap + "Title"),
                    m.get("editor.addDialog.width", "n", Creation.newRowBlock("", 0).widthModules()),
                    thumbnails::rowBlock,
                    model.reason(row == Row.TOP ? EditorModel.Add.ROW_BLOCK_TOP : EditorModel.Add.ROW_BLOCK_BOTTOM),
                    () -> model.addRowBlock(row)));
        }
        return cards;
    }

    private Card device(String id, Group group, DeviceStyle style, String nameKey, String titleKey,
                        EditorModel.Add what) {
        Phases mode = model.phases();
        Creation.DeviceDefaults defaults = Creation.deviceDefaults(style, mode);
        String detail = mode == Phases.THREE
                ? m.get("editor.addDialog.widthPoles", "poles", defaults.transit().size(), "n", defaults.widthModules())
                : m.get("editor.addDialog.width", "n", defaults.widthModules());
        return new Card(id, group, m.get("editor.addDialog.names." + nameKey), m.get(titleKey), detail,
                () -> thumbnails.device(style, mode), model.reason(what), () -> model.addDevice(style));
    }

    private Card accessory(String id, AccessoryType type, String nameKey, String titleKey, Group group,
                           EditorModel.Add what) {
        Phases mode = model.phases();
        int width = Creation.accessoryDefaultWidth(type, Creation.accessoryPhases(type, mode));
        String detail = type != AccessoryType.SOCKET && mode == Phases.THREE
                ? m.get("editor.addDialog.widthThreePhase", "n", width) : m.get("editor.addDialog.width", "n", width);
        return new Card(id, group, m.get("editor.addDialog.names." + nameKey), m.get(titleKey), detail,
                () -> thumbnails.accessory(type, mode), model.reason(what), () -> model.addAccessory(type));
    }
}
