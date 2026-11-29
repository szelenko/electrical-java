package app.electrical.core.editor;

import app.electrical.core.model.CableWire;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import java.util.Map;
import java.util.Optional;

/** The default colour of a new wire, from its start contact. */
public final class WireDefaults {

    /** Default colour of a wire started on a busbar feed, by feed role (0 = L/L1, 1 = N, 2 = L2, 3 = L3). */
    private static final Map<Integer, WireColour> FEED_COLOURS = Map.of(
            0, WireColour.BROWN, 1, WireColour.BLUE, 2, WireColour.BLACK, 3, WireColour.GREY);

    private WireDefaults() {
    }

    /** Default colour of a wire started on feed {@code feedIndex} of a busbar (brown for an unknown role). */
    public static WireColour feedColour(int feedIndex) {
        return FEED_COLOURS.getOrDefault(feedIndex, WireColour.BROWN);
    }

    /**
     * A cable-wire contact gives its wire's colour; a contact of a coloured terminal block gives the block's colour;
     * a busbar feed gives its role colour (L/L1 brown, L2 black, L3 grey, N blue); otherwise a pole or terminal gives
     * the colour of the first wire (in draw order) already attached to it; otherwise {@code fallback}.
     */
    public static WireColour defaultWireColour(PanelContent content, Endpoint start, WireColour fallback) {
        switch (start) {
            case Endpoint.CableWireRef ref -> {
                for (InputCable cable : content.inputCables()) {
                    for (CableWire w : cable.wires()) {
                        if (w.id().equals(ref.cableWireId())) {
                            return w.colour();
                        }
                    }
                }
                for (OutputCable cable : content.outputCables()) {
                    for (CableWire w : cable.wires()) {
                        if (w.id().equals(ref.cableWireId())) {
                            return w.colour();
                        }
                    }
                }
                return fallback;
            }
            case Endpoint.BlockTerminal terminal -> {
                Optional<WireColour> colour = findBlock(content, terminal.terminalBlockId())
                        .flatMap(b -> b.colour().wireColour());
                if (colour.isPresent()) {
                    return colour.get();
                }
            }
            case Endpoint.BusbarFeed feed -> {
                return feedColour(feed.feedIndex());
            }
            case Endpoint.PoleTerminal pole -> {
            }
        }
        String key = start.nodeKey();
        for (Wire w : content.wires()) {
            if (w.start().nodeKey().equals(key) || w.end().nodeKey().equals(key)) {
                return w.colour();
            }
        }
        return fallback;
    }

    private static Optional<TerminalBlock> findBlock(PanelContent content, String id) {
        for (Row row : Row.values()) {
            for (TerminalBlock b : content.row(row)) {
                if (b.id().equals(id)) {
                    return Optional.of(b);
                }
            }
        }
        for (Rail rail : content.rails()) {
            for (TerminalBlock b : rail.terminalBlocks()) {
                if (b.id().equals(id)) {
                    return Optional.of(b);
                }
            }
        }
        return Optional.empty();
    }
}
