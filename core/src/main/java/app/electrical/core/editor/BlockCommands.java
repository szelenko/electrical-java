package app.electrical.core.editor;

import static app.electrical.core.editor.Edit.define;
import static app.electrical.core.editor.Edit.reject;

import app.electrical.core.model.Endpoint;
import app.electrical.core.model.Limits;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/** Commands on terminal blocks: on a rail and in the two terminal rows. */
public final class BlockCommands {

    private BlockCommands() {
    }

    /** Where a block stands: in a terminal row ({@code row} set) or on a rail. */
    private record BlockAt(Optional<Row> row, int railIndex, Rail rail, int index, TerminalBlock block) {
    }

    private static BlockAt blockAt(PanelContent content, String id) {
        for (Row row : Row.values()) {
            List<TerminalBlock> blocks = content.row(row);
            for (int i = 0; i < blocks.size(); i++) {
                if (blocks.get(i).id().equals(id)) {
                    return new BlockAt(Optional.of(row), -1, null, i, blocks.get(i));
                }
            }
        }
        for (int r = 0; r < content.rails().size(); r++) {
            Rail rail = content.rails().get(r);
            for (int i = 0; i < rail.terminalBlocks().size(); i++) {
                if (rail.terminalBlocks().get(i).id().equals(id)) {
                    return new BlockAt(Optional.empty(), r, rail, i, rail.terminalBlocks().get(i));
                }
            }
        }
        throw reject(Rejection.NOT_FOUND, id);
    }

    /** The row a block stands in; empty for a rail block or an unknown id. */
    public static Optional<Row> rowOfBlock(PanelContent content, String id) {
        for (Row row : Row.values()) {
            if (content.row(row).stream().anyMatch(b -> b.id().equals(id))) {
                return Optional.of(row);
            }
        }
        return Optional.empty();
    }

    private static void checkBasics(TerminalBlock block, boolean row) {
        Edit.requireText(block.label(), Limits.MAX_LABEL_LENGTH);
        int max = row ? Limits.MAX_ROW_BLOCK_TERMINALS : Limits.MAX_RAIL_BLOCK_TERMINALS;
        if (block.terminalCount() < 1) {
            throw reject(Rejection.INVALID, "terminals");
        }
        if (block.terminalCount() > max) {
            throw reject(Rejection.LIMIT, row ? "row terminals" : "rail terminals");
        }
        if (row ? block.widthModules() != Limits.rowBlockWidth(block.terminalCount()) : block.widthModules() != 1) {
            throw reject(Rejection.INVALID, "width");
        }
    }

    /** Adds a block (width 1, 1..12 contacts) to a rail. */
    public static Command addBlock(String railId, TerminalBlock block) {
        return define(content -> {
            int railIndex = Edit.railIndexOf(content, railId);
            Rail rail = content.rails().get(railIndex);
            Edit.requireFreeId(content, block.id());
            checkBasics(block, false);
            Placement.checkPlacement(rail, content.railWidthModules(), block.offsetModules(), block.widthModules())
                    .ifPresent(error -> {
                        throw reject(error);
                    });
            Rail next = Edit.sortedRail(Edit.withBlocks(rail, Edit.append(rail.terminalBlocks(), block)));
            return Edit.settle(content, Edit.replaceRail(content, railIndex, next), 0);
        });
    }

    /** Adds a block (1..60 contacts, width {@code ceil(contacts / 2)}) to a terminal row. */
    public static Command addRowBlock(Row row, TerminalBlock block) {
        return define(content -> {
            List<TerminalBlock> blocks = content.row(row);
            if (blocks.size() >= Limits.MAX_ROW_BLOCKS) {
                throw reject(Rejection.LIMIT, "row blocks");
            }
            Edit.requireFreeId(content, block.id());
            checkBasics(block, true);
            Placement.checkRowPlacement(blocks, content.railWidthModules(), block.offsetModules(),
                    block.widthModules()).ifPresent(error -> {
                        throw reject(error);
                    });
            return Edit.settle(content, Edit.withRow(content, row, Edit.sortedRow(Edit.append(blocks, block))), 0);
        });
    }

    /**
     * Colour, label and contact count of a block. A rail block keeps width 1 (1..12 contacts); a row block's width
     * follows {@code ceil(contacts / 2)} and must still fit. Fewer contacts delete the wires attached to the removed
     * ones.
     */
    public static Command updateBlock(String id, BlockPatch patch) {
        return define(content -> {
            BlockAt at = blockAt(content, id);
            TerminalBlock block = at.block();
            boolean row = at.row().isPresent();
            int terminalCount = patch.terminalCount().orElse(block.terminalCount());
            var colour = patch.colour().orElse(block.colour());
            String label = patch.label().orElse(block.label());
            int width = row ? Limits.rowBlockWidth(terminalCount) : 1;
            if (terminalCount == block.terminalCount() && colour == block.colour() && label.equals(block.label())) {
                return Edit.Done.of(content);
            }
            TerminalBlock updated = new TerminalBlock(id, block.offsetModules(), width, terminalCount, colour, label);
            checkBasics(updated, row);
            if (row && width != block.widthModules()) {
                Placement.checkRowPlacement(content.row(at.row().get()), content.railWidthModules(), id,
                        block.offsetModules(), width).ifPresent(error -> {
                            throw reject(error);
                        });
            }
            PanelContent after = row
                    ? Edit.withRow(content, at.row().get(),
                            Edit.replaceAt(content.row(at.row().get()), at.index(), updated))
                    : Edit.replaceRail(content, at.railIndex(),
                            Edit.withBlocks(at.rail(), Edit.replaceAt(at.rail().terminalBlocks(), at.index(), updated)));
            Edit.Done cascade = terminalCount < block.terminalCount()
                    ? Edit.dropWires(after, e -> e instanceof Endpoint.BlockTerminal t
                            && t.terminalBlockId().equals(id) && t.terminalIndex() >= terminalCount)
                    : Edit.Done.of(after);
            return Edit.settle(content, cascade.content(), cascade.removedWires());
        });
    }

    /** Deletes a block with the wires attached to it. */
    public static Command removeBlock(String id) {
        return define(content -> {
            BlockAt at = blockAt(content, id);
            PanelContent after = at.row().isPresent()
                    ? Edit.withRow(content, at.row().get(), Edit.removeAt(content.row(at.row().get()), at.index()))
                    : Edit.replaceRail(content, at.railIndex(),
                            Edit.withBlocks(at.rail(), Edit.removeAt(at.rail().terminalBlocks(), at.index())));
            Edit.Done cascade = Edit.dropWires(after, Edit.onItems(Set.of(id)));
            return Edit.settle(content, cascade.content(), cascade.removedWires());
        });
    }

    /** Moves a terminal-row block within its row; the id and its wires are preserved. */
    public static Command moveRowBlock(String blockId, int offsetModules) {
        return moveRowBlock(blockId, offsetModules, Optional.empty());
    }

    /**
     * Moves a terminal-row block to {@code offsetModules} of its row, or of the row {@code toRow} (a drag between
     * rows: the exact drop offset, a taken place or a full row is rejected); the id and its wires are preserved.
     */
    public static Command moveRowBlock(String blockId, int offsetModules, Row toRow) {
        return moveRowBlock(blockId, offsetModules, Optional.of(toRow));
    }

    private static Command moveRowBlock(String blockId, int offsetModules, Optional<Row> toRow) {
        return define(content -> {
            Row from = rowOfBlock(content, blockId).orElseThrow(() -> reject(Rejection.NOT_FOUND, blockId));
            Row to = toRow.orElse(from);
            List<TerminalBlock> source = content.row(from);
            TerminalBlock block = source.stream().filter(b -> b.id().equals(blockId)).findFirst().orElseThrow();
            if (to == from) {
                if (block.offsetModules() == offsetModules) {
                    return Edit.Done.of(content);
                }
                Placement.checkRowPlacement(source, content.railWidthModules(), blockId, offsetModules,
                        block.widthModules()).ifPresent(error -> {
                            throw reject(error);
                        });
                List<TerminalBlock> row = Edit.sortedRow(source.stream()
                        .map(b -> b == block ? Edit.withBlockOffset(block, offsetModules) : b).toList());
                return Edit.settle(content, Edit.withRow(content, from, row), 0);
            }
            return Edit.settle(content, relocate(content, block, from, to, offsetModules), 0);
        });
    }

    /** Takes {@code block} out of row {@code from} and puts it into row {@code to} at {@code offsetModules}. */
    private static PanelContent relocate(PanelContent content, TerminalBlock block, Row from, Row to,
            int offsetModules) {
        List<TerminalBlock> target = content.row(to);
        if (target.size() >= Limits.MAX_ROW_BLOCKS) {
            throw reject(Rejection.LIMIT, "row blocks");
        }
        Placement.checkRowPlacement(target, content.railWidthModules(), offsetModules, block.widthModules())
                .ifPresent(error -> {
                    throw reject(error);
                });
        PanelContent removed = Edit.withRow(content, from, content.row(from).stream().filter(b -> b != block).toList());
        return Edit.withRow(removed, to,
                Edit.sortedRow(Edit.append(target, Edit.withBlockOffset(block, offsetModules))));
    }

    /**
     * Moves a terminal-row block to the other row (block properties action): the same offset when free, otherwise
     * the nearest free offset; rejected when that row has no room or already holds 60 blocks.
     */
    public static Command moveBlockToOtherRow(String blockId) {
        return define(content -> {
            Row from = rowOfBlock(content, blockId).orElseThrow(() -> reject(Rejection.NOT_FOUND, blockId));
            Row to = from == Row.TOP ? Row.BOTTOM : Row.TOP;
            TerminalBlock block = content.row(from).stream().filter(b -> b.id().equals(blockId)).findFirst()
                    .orElseThrow();
            List<TerminalBlock> target = content.row(to);
            if (target.size() >= Limits.MAX_ROW_BLOCKS) {
                throw reject(Rejection.LIMIT, "row blocks");
            }
            OptionalInt offset = Placement.nearestFreeRowOffset(target, content.railWidthModules(), null,
                    block.offsetModules(), block.widthModules());
            if (offset.isEmpty()) {
                throw reject(Rejection.ROW_NO_ROOM);
            }
            return Edit.settle(content, relocate(content, block, from, to, offset.getAsInt()), 0);
        });
    }
}
