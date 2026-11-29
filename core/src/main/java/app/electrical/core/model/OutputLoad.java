package app.electrical.core.model;

/** What an output cable feeds; selects the drawn icon (drawing only). */
public enum OutputLoad implements Coded {
    SOCKET("socket"),
    LIGHTING("lighting");

    private final String code;

    OutputLoad(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }
}
