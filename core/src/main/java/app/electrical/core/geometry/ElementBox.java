package app.electrical.core.geometry;

import java.util.Optional;

/**
 * The box of an element on a rail.
 *
 * @param kind       device, ATS or accessory
 * @param poleCount  poles of a device; for an ATS the number of inputs; for an accessory the terminals on the input side
 * @param outputCount output terminals (a device has {@code poleCount}, an ATS 2 or 4, an accessory those on its output side)
 * @param coil       a device with a coil: A1 / A2 take the last slot of the input / output edge
 * @param roles      role indexes per side in drawing order (ATS, accessory); empty for a device
 */
public record ElementBox(
        String id,
        String railId,
        int railIndex,
        int x,
        int y,
        int w,
        int h,
        Kind kind,
        int poleCount,
        int outputCount,
        boolean coil,
        Optional<TerminalRoles> roles,
        boolean sidesSwapped) {

    /** Element kind. */
    public enum Kind {
        DEVICE, ATS, ACCESSORY
    }

    public int widthModules() {
        return w / Geometry.MODULE;
    }
}
