package app.electrical.core.model;

/** Terminal side of a pole endpoint: input or output edge, or the coil terminal (A1 = index 0, A2 = index 1). */
public enum PoleSide implements Coded {
    INPUT("input"),
    OUTPUT("output"),
    COIL("coil");

    private final String code;

    PoleSide(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }
}
