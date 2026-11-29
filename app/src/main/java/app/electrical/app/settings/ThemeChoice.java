package app.electrical.app.settings;

/** The user's theme choice: mode × palette = the 8 web themes. */
public record ThemeChoice(ThemeMode mode, ThemePalette palette) {

    public static final ThemeChoice DEFAULT = new ThemeChoice(ThemeMode.SYSTEM, ThemePalette.BLUE);
}
