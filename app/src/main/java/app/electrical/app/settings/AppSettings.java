package app.electrical.app.settings;

import app.electrical.app.i18n.Messages;
import java.util.Locale;

/**
 * The persisted settings. {@code addElementPhases} is the phase mode (1 or 3) of the add-element dialog; any
 * other stored value means 1. {@code translucent} is the editor's translucent mode. {@code addElementSize} is the
 * remembered size of the add-element dialog. {@code autoUpdateCheck} switches the silent update check at startup;
 * {@code lastUpdateCheck} is the time of the last successful check in epoch seconds (0 = never).
 * {@code lastRunVersion} is the application version of the previous run ("" = none recorded): a different running version
 * means an upgrade, which is backed up at startup.
 */
public record AppSettings(ThemeChoice theme, Locale language, int addElementPhases, boolean translucent,
                          WindowSize addElementSize, boolean autoUpdateCheck, long lastUpdateCheck,
                          String lastRunVersion) {

    public static final AppSettings DEFAULT = new AppSettings(ThemeChoice.DEFAULT, Messages.UK, 1, false,
            WindowSize.UNSET, true, 0, "");

    public AppSettings {
        addElementPhases = addElementPhases == 3 ? 3 : 1;
        lastUpdateCheck = Math.max(0, lastUpdateCheck);
        lastRunVersion = lastRunVersion == null ? "" : lastRunVersion.strip();
    }
}
