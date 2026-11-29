package app.electrical.core.editor;

/**
 * Why a command refused to change the panel. The {@link #code()} is the key suffix of the user message
 * ({@code editor.rejection.<code>}); {@link #LIMIT} carries the limit name as the detail of the result.
 */
public enum Rejection {
    INVALID_SIZE("invalidSize"),
    TOO_NARROW_FOR_COIL("tooNarrowForCoil"),
    NEGATIVE_OFFSET("negativeOffset"),
    OUT_OF_RAIL("outOfRail"),
    OVERLAP("overlap"),
    TOO_NARROW_FOR_POLES("tooNarrowForPoles"),
    TOO_NARROW_FOR_ATS("tooNarrowForAts"),
    OUT_OF_ROW("outOfRow"),
    RAIL_TOO_NARROW("railTooNarrow"),
    ROW_OVERFLOW("rowOverflow"),
    NOT_FOUND("notFound"),
    DUPLICATE_ID("duplicateId"),
    /** A count or coordinate limit; the detail names it, see {@link CommandResult.Rejected#detail()}. */
    LIMIT("limit"),
    INVALID("invalid"),
    LAST_INPUT_CABLE("lastInputCable"),
    LAST_CABLE_WIRE("lastCableWire"),
    SAME_TERMINAL("sameTerminal"),
    READ_ONLY("readOnly"),
    BUSBAR_NO_ROOM("busbarNoRoom"),
    BUSBAR_RANGE("busbarRange"),
    COIL_UNDER_BUSBAR("coilUnderBusbar"),
    ROW_NO_ROOM("rowNoRoom"),
    /** An add action found no free place on the rail or in the row (the web's {@code editor.reason.noRoom}). */
    NO_ROOM("noRoom");

    private final String code;

    Rejection(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
