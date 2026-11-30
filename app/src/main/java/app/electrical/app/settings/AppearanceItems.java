package app.electrical.app.settings;

import app.electrical.app.i18n.Messages;
import java.util.Locale;
import javafx.beans.binding.Bindings;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/** The items of the Settings > Appearance menu: mode and accent palette (counterpart of the web appearance menu). */
public final class AppearanceItems {

    private static final double SWATCH_RADIUS = 7;

    private AppearanceItems() {
    }

    /** Fills {@code menu} with the mode radios, a separator and the palette radios (with colour swatches). */
    public static void addTo(Menu menu, Messages messages, Appearance appearance) {
        var items = menu.getItems();
        ToggleGroup modes = new ToggleGroup();
        items.add(heading(messages.get("appearance.mode")));
        for (ThemeMode mode : ThemeMode.values()) {
            RadioMenuItem item = new RadioMenuItem(messages.get("appearance.modes." + key(mode)));
            item.setId("mode-" + key(mode));
            item.setToggleGroup(modes);
            item.setSelected(appearance.choiceProperty().get().mode() == mode);
            item.setOnAction(e -> appearance.choiceProperty().set(
                    new ThemeChoice(mode, appearance.choiceProperty().get().palette())));
            items.add(item);
        }
        items.addAll(new SeparatorMenuItem(), heading(messages.get("appearance.palette")));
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
            items.add(item);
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
