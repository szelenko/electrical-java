package app.electrical.core.editor;

import app.electrical.core.model.Busbar;
import app.electrical.core.model.Element;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Lookup maps over one content snapshot; build once per snapshot. */
public final class ContentIndex {

    /** An item together with the rail it stands on. */
    public record OnRail<T>(T item, Rail rail, int railIndex) {
    }

    /** A terminal block: on a rail ({@code rail} set) or in a terminal row ({@code row} set). */
    public record BlockEntry(TerminalBlock block, Optional<Rail> rail, Optional<Row> row) {
    }

    private final Map<String, OnRail<Rail>> rails = new HashMap<>();
    private final Map<String, OnRail<Element>> elements = new HashMap<>();
    private final Map<String, BlockEntry> blocks = new HashMap<>();
    private final Map<String, OnRail<Busbar>> busbars = new HashMap<>();
    private final Map<String, InputCable> inputCables = new HashMap<>();
    private final Map<String, OutputCable> outputCables = new HashMap<>();
    private final Set<String> cableWires = new HashSet<>();
    private final Map<String, Wire> wires = new HashMap<>();

    private ContentIndex() {
    }

    public static ContentIndex of(PanelContent content) {
        ContentIndex index = new ContentIndex();
        for (Row row : Row.values()) {
            for (TerminalBlock block : content.row(row)) {
                index.blocks.put(block.id(), new BlockEntry(block, Optional.empty(), Optional.of(row)));
            }
        }
        for (int i = 0; i < content.rails().size(); i++) {
            Rail rail = content.rails().get(i);
            index.rails.put(rail.id(), new OnRail<>(rail, rail, i));
            for (Element element : rail.elements()) {
                index.elements.put(element.id(), new OnRail<>(element, rail, i));
            }
            for (TerminalBlock block : rail.terminalBlocks()) {
                index.blocks.put(block.id(), new BlockEntry(block, Optional.of(rail), Optional.empty()));
            }
            for (Busbar busbar : rail.busbars()) {
                index.busbars.put(busbar.id(), new OnRail<>(busbar, rail, i));
            }
        }
        for (InputCable cable : content.inputCables()) {
            index.inputCables.put(cable.id(), cable);
            cable.wires().forEach(w -> index.cableWires.add(w.id()));
        }
        for (OutputCable cable : content.outputCables()) {
            index.outputCables.put(cable.id(), cable);
            cable.wires().forEach(w -> index.cableWires.add(w.id()));
        }
        content.wires().forEach(w -> index.wires.put(w.id(), w));
        return index;
    }

    public Optional<OnRail<Rail>> rail(String id) {
        return Optional.ofNullable(rails.get(id));
    }

    public Optional<OnRail<Element>> element(String id) {
        return Optional.ofNullable(elements.get(id));
    }

    public Optional<BlockEntry> block(String id) {
        return Optional.ofNullable(blocks.get(id));
    }

    public Optional<OnRail<Busbar>> busbar(String id) {
        return Optional.ofNullable(busbars.get(id));
    }

    /** Whether the referenced item exists (selection invalidation after a command, undo or redo). */
    public boolean exists(ItemRef ref) {
        String id = ref.id();
        return switch (ref.kind()) {
            case RAIL -> rails.containsKey(id);
            case ELEMENT -> elements.containsKey(id);
            case BLOCK -> blocks.containsKey(id);
            case BUSBAR -> busbars.containsKey(id);
            case INPUT_CABLE -> inputCables.containsKey(id);
            case OUTPUT_CABLE -> outputCables.containsKey(id);
            case CABLE_WIRE -> cableWires.contains(id);
            case WIRE -> wires.containsKey(id);
        };
    }
}
