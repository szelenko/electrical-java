package app.electrical.core.model;

/** Look and creation defaults of a device; only the coil styles influence terminals. */
public enum DeviceStyle implements Coded {
    BREAKER("breaker", false),
    RCD("rcd", false),
    VOLTAGE_RELAY("voltageRelay", false),
    RCBO("rcbo", false),
    SWITCH("switch", false),
    CONTACTOR("contactor", true),
    IMPULSE_RELAY("impulseRelay", true);

    private final String code;
    private final boolean coil;

    DeviceStyle(String code, boolean coil) {
        this.code = code;
        this.coil = coil;
    }

    @Override
    public String code() {
        return code;
    }

    /** Whether the style has a coil (terminals A1 and A2 that conduct nothing). */
    public boolean hasCoil() {
        return coil;
    }
}
