package app.electrical.core.model;

/** The only allowed wire colours. */
public enum WireColour implements Coded {
    BLACK("black"),
    BROWN("brown"),
    RED("red"),
    BLUE("blue"),
    GREY("grey"),
    GREEN_YELLOW("green-yellow");

    private final String code;

    WireColour(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }
}
