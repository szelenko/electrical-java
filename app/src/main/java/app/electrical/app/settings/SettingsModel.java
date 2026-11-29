package app.electrical.app.settings;

import app.electrical.app.Background;
import java.util.Locale;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;

/**
 * The observable settings; every change is saved on the background worker (a failed save is ignored: the
 * setting just applies for this session). Properties are used on the FX thread only.
 */
public final class SettingsModel {

    private final SettingsFile file;
    private final Background background;
    private final ObjectProperty<ThemeChoice> theme;
    private final ObjectProperty<Locale> language;
    private final IntegerProperty addElementPhases;
    private final BooleanProperty translucent;
    private final ObjectProperty<WindowSize> addElementSize;

    public SettingsModel(SettingsFile file, Background background) {
        this.file = file;
        this.background = background;
        AppSettings loaded = file.load();
        theme = new SimpleObjectProperty<>(loaded.theme());
        language = new SimpleObjectProperty<>(loaded.language());
        addElementPhases = new SimpleIntegerProperty(loaded.addElementPhases());
        translucent = new SimpleBooleanProperty(loaded.translucent());
        addElementSize = new SimpleObjectProperty<>(loaded.addElementSize());
        theme.addListener(o -> save());
        language.addListener(o -> save());
        addElementPhases.addListener(o -> save());
        translucent.addListener(o -> save());
        addElementSize.addListener(o -> save());
    }

    public ObjectProperty<ThemeChoice> themeProperty() {
        return theme;
    }

    public ObjectProperty<Locale> languageProperty() {
        return language;
    }

    /** The phase mode (1 or 3) of the add-element dialog. */
    public IntegerProperty addElementPhasesProperty() {
        return addElementPhases;
    }

    /** The translucent mode of the editor. */
    public BooleanProperty translucentProperty() {
        return translucent;
    }

    /** The remembered size of the add-element dialog ({@link WindowSize#UNSET} until it is resized). */
    public ObjectProperty<WindowSize> addElementSizeProperty() {
        return addElementSize;
    }

    private void save() {
        AppSettings snapshot = new AppSettings(theme.get(), language.get(), addElementPhases.get(),
                translucent.get(), addElementSize.get());
        background.run(() -> {
            file.save(snapshot);
            return snapshot;
        }, saved -> { }, failure -> { });
    }
}
