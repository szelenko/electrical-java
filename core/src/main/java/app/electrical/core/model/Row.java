package app.electrical.core.model;

/** One of the two terminal rows: above the rails or below the rails and the cables. */
public enum Row implements Coded {
    TOP("top"),
    BOTTOM("bottom");

    private final String code;

    Row(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }
}
