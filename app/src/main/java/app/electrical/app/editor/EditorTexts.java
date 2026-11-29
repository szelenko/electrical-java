package app.electrical.app.editor;

import app.electrical.app.i18n.Messages;
import app.electrical.core.editor.CommandResult;
import app.electrical.core.editor.Rejection;
import app.electrical.core.model.Limits;
import java.util.Map;

/** User-facing texts of command results (the web {@code editor/messages.ts}). */
final class EditorTexts {

    private record LimitText(String key, int max) {
        static final int NO_MAX = -1;
    }

    private static final Map<String, LimitText> LIMITS = Map.ofEntries(
            Map.entry("rails", new LimitText("editor.limit.rails", Limits.MAX_RAILS)),
            Map.entry("input cables", new LimitText("editor.limit.inputCables", Limits.MAX_INPUT_CABLES)),
            Map.entry("output cables", new LimitText("editor.limit.outputCables", Limits.MAX_OUTPUT_CABLES)),
            Map.entry("cable wires", new LimitText("editor.limit.cableWires", Limits.MAX_CABLE_WIRES)),
            Map.entry("wires", new LimitText("editor.limit.wires", Limits.MAX_WIRES)),
            Map.entry("bends", new LimitText("editor.limit.bends", LimitText.NO_MAX)),
            Map.entry("row blocks", new LimitText("editor.limit.rowBlocks", Limits.MAX_ROW_BLOCKS)),
            Map.entry("row terminals", new LimitText("editor.limit.rowTerminals", Limits.MAX_ROW_BLOCK_TERMINALS)),
            Map.entry("rail terminals", new LimitText("editor.limit.railTerminals", Limits.MAX_RAIL_BLOCK_TERMINALS)),
            Map.entry("busbars", new LimitText("editor.limit.busbars", Limits.MAX_BUSBARS_PER_RAIL)),
            Map.entry("coordinates", new LimitText("editor.limit.coordinates", Limits.MAX_COORD_U / 10)));

    private EditorTexts() {
    }

    static String rejection(Messages messages, CommandResult.Rejected rejected) {
        return rejection(messages, rejected.reason(), rejected.detail());
    }

    static String rejection(Messages messages, Rejection reason, String detail) {
        if (reason == Rejection.LIMIT) {
            LimitText limit = LIMITS.get(detail);
            if (limit == null) {
                return messages.get("editor.limit.default");
            }
            return limit.max() == LimitText.NO_MAX ? messages.get(limit.key()) : messages.get(limit.key(), "max", limit.max());
        }
        if (reason == Rejection.READ_ONLY) {
            return messages.get("editor.readOnly");
        }
        if (reason == Rejection.NO_ROOM) {
            return messages.get("editor.reason.noRoom");
        }
        return messages.get("editor.rejection." + reason.code());
    }

    static String removedWires(Messages messages, int n) {
        return messages.get("editor.removedWires", "n", n);
    }
}
