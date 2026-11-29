package app.electrical.core.model;

import java.util.List;

/** Busbar type; feeds are addressed by role (0 = L/L1, 1 = N, 2 = L2, 3 = L3). */
public enum BusbarType implements Coded {
    L("L", List.of(0)),
    LN("LN", List.of(0, 1)),
    L3("L3", List.of(0, 2, 3)),
    L3N("L3N", List.of(0, 2, 3, 1));

    /** Feed roles of the three-phase counter: L1, L2, L3. */
    public static final List<Integer> PHASE_FEEDS = List.of(0, 2, 3);
    /** Feed role of the neutral. */
    public static final int NEUTRAL_FEED = 1;

    private final String code;
    private final List<Integer> feeds;

    BusbarType(String code, List<Integer> feeds) {
        this.code = code;
        this.feeds = feeds;
    }

    @Override
    public String code() {
        return code;
    }

    /** Feed roles of this type in drawing order (left to right). */
    public List<Integer> feeds() {
        return feeds;
    }

    /** Whether the covered devices are re-phased per device (three-phase types). */
    public boolean rotates() {
        return this == L3 || this == L3N;
    }

    public boolean hasNeutral() {
        return feeds.contains(NEUTRAL_FEED);
    }
}
