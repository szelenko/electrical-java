package app.electrical.app.settings;

import app.electrical.app.i18n.Messages;
import java.util.Locale;
import javafx.beans.binding.Bindings;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignP;

/** The appearance menu (counterpart of the web {@code AppearanceMenu}): mode and accent palette. */
public final class AppearanceMenu extends MenuButton {

    private static final double SWATCH_RADIUS = 7;

    public AppearanceMenu(Messages messages, Appearance appearance) {
        setGraphic(new FontIcon(MaterialDesignP.PALETTE));
        setId("appearanceMenu");
        getStyleClass().add("flat");
        setAccessibleText(messages.get("appearance.title"));

        ToggleGroup modes = new ToggleGroup();
        MenuItem modeHeading = heading(messages.get("appearance.mode"));
        getItems().add(modeHeading);
        for (ThemeMode mode : ThemeMode.values()) {
            RadioMenuItem item = new RadioMenuItem(messages.get("appearance.modes." + key(mode)));
            item.setId("mode-" + key(mode));
            item.setToggleGroup(modes);
            item.setSelected(appearance.choiceProperty().get().mode() == mode);
            item.setOnAction(e -> appearance.choiceProperty().set(
                    new ThemeChoice(mode, appearance.choiceProperty().get().palette())));
            getItems().add(item);
        }
        getItems().addAll(new SeparatorMenuItem(), heading(messages.get("appearance.palette")));
        ToggleGroup palettes = new ToggleGroup();
        for (ThemePalette palette : ThemePalette.values()) {
            RadioMenuItem item = new RadioMenuItem(messages.get("appearance.palettes." + key(palette)));
            item.setId("palette-" + key(palette));
            item.setToggleGroup(palettes);
            Circle swatch = new Circle(SWATCH_RADIUS);
            swatch.fillProperty().bind(Bindings.createObjectBinding(
                    () -> Color.web(palette.accent(appearance.darkProperty().get())), appearance.darkProperty()));
            item.setGraphic(swatch);
            item.setSelected(appearance.choiceProperty().get().palette() == palette);
            item.setOnAction(e -> appearance.choiceProperty().set(
                    new ThemeChoice(appearance.choiceProperty().get().mode(), palette)));
            getItems().add(item);
        }
    }

    private static MenuItem heading(String text) {
        MenuItem item = new MenuItem(text);
        item.setDisable(true);
        return item;
    }

    private static String key(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
