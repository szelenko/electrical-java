package app.electrical.app.settings;

import app.electrical.app.Background;
import java.util.Locale;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.LongProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleLongProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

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
    private final BooleanProperty autoUpdateCheck;
    private final LongProperty lastUpdateCheck;
    private final StringProperty lastRunVersion;

    public SettingsModel(SettingsFile file, Background background) {
        this.file = file;
        this.background = background;
        AppSettings loaded = file.load();
        theme = new SimpleObjectProperty<>(loaded.theme());
        language = new SimpleObjectProperty<>(loaded.language());
        addElementPhases = new SimpleIntegerProperty(loaded.addElementPhases());
        translucent = new SimpleBooleanProperty(loaded.translucent());
        addElementSize = new SimpleObjectProperty<>(loaded.addElementSize());
        autoUpdateCheck = new SimpleBooleanProperty(loaded.autoUpdateCheck());
        lastUpdateCheck = new SimpleLongProperty(loaded.lastUpdateCheck());
        lastRunVersion = new SimpleStringProperty(loaded.lastRunVersion());
        theme.addListener(o -> save());
        language.addListener(o -> save());
        addElementPhases.addListener(o -> save());
        translucent.addListener(o -> save());
        addElementSize.addListener(o -> save());
        autoUpdateCheck.addListener(o -> save());
        lastUpdateCheck.addListener(o -> save());
        lastRunVersion.addListener(o -> save());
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

    /** Whether the application checks for updates by itself at startup (at most once per day). */
    public BooleanProperty autoUpdateCheckProperty() {
        return autoUpdateCheck;
    }

    /** The time of the last update check, epoch seconds (0 = never). */
    public LongProperty lastUpdateCheckProperty() {
        return lastUpdateCheck;
    }

    /** The version that ran last ("" = none recorded); set after the startup backup of an upgrade. */
    public StringProperty lastRunVersionProperty() {
        return lastRunVersion;
    }

    private void save() {
        AppSettings snapshot = new AppSettings(theme.get(), language.get(), addElementPhases.get(),
                translucent.get(), addElementSize.get(), autoUpdateCheck.get(), lastUpdateCheck.get(), lastRunVersion.get());
        background.run(() -> {
            file.save(snapshot);
            return snapshot;
        }, saved -> { }, failure -> { });
    }
}
