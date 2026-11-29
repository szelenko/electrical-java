package app.electrical.app.settings;

import app.electrical.app.i18n.Messages;
import java.util.Locale;

/**
 * The persisted settings. {@code addElementPhases} is the phase mode (1 or 3) of the add-element dialog; any
 * other stored value means 1.
 */
public record AppSettings(ThemeChoice theme, Locale language, int addElementPhases) {

    public static final AppSettings DEFAULT = new AppSettings(ThemeChoice.DEFAULT, Messages.UK, 1);

    public AppSettings {
        addElementPhases = addElementPhases == 3 ? 3 : 1;
    }
}
