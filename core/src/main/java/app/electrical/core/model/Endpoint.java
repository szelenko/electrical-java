package app.electrical.core.model;

import java.util.Objects;

/** One end of a panel wire. */
public sealed interface Endpoint {

    /**
     * Stable identity of the electrical node the endpoint denotes ({@code contactSide} is not part of it); the
     * format is defined once, by the static key builders below.
     */
    String nodeKey();

    /** Node key of a pole, ATS, coil or accessory terminal: {@code p:elementId:poleIndex:side}. */
    static String poleKey(String elementId, int poleIndex, PoleSide side) {
        return "p:" + elementId + ":" + poleIndex + ":" + side.code();
    }

    /** Node key of a terminal-block contact: {@code t:blockId:index}. */
    static String blockKey(String terminalBlockId, int terminalIndex) {
        return "t:" + terminalBlockId + ":" + terminalIndex;
    }

    /** Node key of a cable wire: {@code w:cableWireId}. */
    static String cableWireKey(String cableWireId) {
        return "w:" + cableWireId;
    }

    /** Node key of a busbar feed: {@code b:busbarId:feed}. */
    static String feedKey(String busbarId, int feedIndex) {
        return "b:" + busbarId + ":" + feedIndex;
    }

    /**
     * A terminal of an element: a pole terminal, an ATS terminal, a coil terminal ({@link PoleSide#COIL}) or an
     * accessory terminal; {@code poleIndex} is the pole or the role index.
     */
    record PoleTerminal(String elementId, int poleIndex, PoleSide side) implements Endpoint {
        public PoleTerminal {
            Objects.requireNonNull(elementId);
            Objects.requireNonNull(side);
        }

        @Override
        public String nodeKey() {
            return Endpoint.poleKey(elementId, poleIndex, side);
        }
    }

    /** A contact of a terminal block, attached at a drawing-only {@code contactSide}. */
    record BlockTerminal(String terminalBlockId, int terminalIndex, ContactSide contactSide) implements Endpoint {
        public BlockTerminal {
            Objects.requireNonNull(terminalBlockId);
            Objects.requireNonNull(contactSide);
        }

        @Override
        public String nodeKey() {
            return Endpoint.blockKey(terminalBlockId, terminalIndex);
        }
    }

    /** A wire of an input or output cable. */
    record CableWireRef(String cableWireId) implements Endpoint {
        public CableWireRef {
            Objects.requireNonNull(cableWireId);
        }

        @Override
        public String nodeKey() {
            return Endpoint.cableWireKey(cableWireId);
        }
    }

    /** A feed of a busbar (0 = L/L1, 1 = N, 2 = L2, 3 = L3). */
    record BusbarFeed(String busbarId, int feedIndex) implements Endpoint {
        public BusbarFeed {
            Objects.requireNonNull(busbarId);
        }

        @Override
        public String nodeKey() {
            return Endpoint.feedKey(busbarId, feedIndex);
        }
    }
}
