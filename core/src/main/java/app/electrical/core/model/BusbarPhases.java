package app.electrical.core.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The per-device feed assignment of a three-phase busbar ({@code L3} / {@code L3N}, panel-domain "Busbars"): a phase
 * counter runs over the covered devices; the poles take the next phases and the last pole of a 2- or 4-pole device is
 * N (feed 1 on {@code L3N}, unjoined on {@code L3}). Shared by the short-circuit check and the drawing.
 */
public final class BusbarPhases {

    /** Feed role of a pole that no feed joins. */
    public static final int UNJOINED = -1;

    /**
     * @param feeds feed role of every pole input of the device by pole index, {@link #UNJOINED} when no feed joins it
     */
    public record DevicePhases(Device device, List<Integer> feeds) {
        public DevicePhases {
            feeds = List.copyOf(feeds);
        }
    }

    private BusbarPhases() {
    }

    /** The assignment over {@code devices} (see {@link BusbarCoverage.Result#devices()}); empty for the other types. */
    public static List<DevicePhases> assign(BusbarType type, List<Device> devices) {
        if (!type.rotates()) {
            return List.of();
        }
        int neutral = type.hasNeutral() ? BusbarType.NEUTRAL_FEED : UNJOINED;
        int k = 0;
        List<DevicePhases> result = new ArrayList<>();
        for (Device device : devices) {
            int poles = device.poles().size();
            List<Integer> feeds = new ArrayList<>(Collections.nCopies(poles, UNJOINED));
            int phasePoles = poles >= 3 ? 3 : 1;
            // a pole-less device (invalid) has nothing to join but still advances the counter like a 1-pole one
            for (int pole = 0; pole < Math.min(phasePoles, poles); pole++) {
                feeds.set(pole, BusbarType.PHASE_FEEDS.get((k + pole) % 3));
            }
            k += phasePoles;
            if (poles == 2 || poles == 4) {
                feeds.set(poles - 1, neutral);
            }
            result.add(new DevicePhases(device, feeds));
        }
        return result;
    }
}
