package app.electrical.app.settings;

import app.electrical.app.i18n.Messages;
import java.util.Locale;

/**
 * The persisted settings. {@code addElementPhases} is the phase mode (1 or 3) of the add-element dialog; any
 * other stored value means 1. {@code translucent} is the editor's translucent mode. {@code addElementSize} is the
 * remembered size of the add-element dialog.
 */
public record AppSettings(ThemeChoice theme, Locale language, int addElementPhases, boolean translucent,
                          WindowSize addElementSize) {

    public static final AppSettings DEFAULT = new AppSettings(ThemeChoice.DEFAULT, Messages.UK, 1, false,
            WindowSize.UNSET);

    public AppSettings {
        addElementPhases = addElementPhases == 3 ? 3 : 1;
    }
}
