package app.electrical.app.settings;

/** The accent palettes of the web themes (blue, green, orange, violet), each with a light and a dark accent. */
public enum ThemePalette {
    BLUE("#0a64d6", "#8ab4ff"),
    GREEN("#1b7f3b", "#7bd88f"),
    ORANGE("#c25e00", "#ffb066"),
    VIOLET("#6a3fc2", "#c2a6ff");

    private final String lightAccent;
    private final String darkAccent;

    ThemePalette(String lightAccent, String darkAccent) {
        this.lightAccent = lightAccent;
        this.darkAccent = darkAccent;
    }

    public String accent(boolean dark) {
        return dark ? darkAccent : lightAccent;
    }
}
