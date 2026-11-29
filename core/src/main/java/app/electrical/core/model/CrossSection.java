package app.electrical.core.model;

/** Standard wire cross-section series (mm²); affects only the drawn thickness. */
public enum CrossSection implements Coded {
    MM2_1("1"),
    MM2_1_5("1.5"),
    MM2_2_5("2.5"),
    MM2_4("4"),
    MM2_6("6");

    private final String code;

    CrossSection(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }
}
