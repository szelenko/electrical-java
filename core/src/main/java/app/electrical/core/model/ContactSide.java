package app.electrical.core.model;

/** Where on a terminal block a wire is attached (drawing only): top/bottom in a row, left/right on a rail. */
public enum ContactSide implements Coded {
    TOP("top"),
    BOTTOM("bottom"),
    LEFT("left"),
    RIGHT("right");

    private final String code;

    ContactSide(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }
}
