package app.electrical.core.model;

/** State of an ATS: source A, source B or off. */
public enum AtsState implements Coded {
    A("A"),
    B("B"),
    OFF("off");

    private final String code;

    AtsState(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }
}
