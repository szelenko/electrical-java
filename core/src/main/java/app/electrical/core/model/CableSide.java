package app.electrical.core.model;

/** Side of the drawing a cable kind is placed on (drawing only). */
public enum CableSide implements Coded {
    TOP("top"),
    BOTTOM("bottom"),
    LEFT("left"),
    RIGHT("right");

    private final String code;

    CableSide(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }
}
