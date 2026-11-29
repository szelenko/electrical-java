package app.electrical.core.editor;

import app.electrical.core.model.PanelContent;
import java.util.Objects;

/** The outcome of a command: the new content with notice data, or a rejection that leaves the panel untouched. */
public sealed interface CommandResult {

    /**
     * @param content       the new content; the same instance as the input when the command changed nothing
     * @param removedWires  wires deleted together with a removed terminal (the "N wires removed" notice)
     * @param rephasedBusbar a busbar type change to or from a three-phase type: the covered poles may be re-phased
     */
    record Applied(PanelContent content, int removedWires, boolean rephasedBusbar) implements CommandResult {
        public Applied {
            Objects.requireNonNull(content);
        }
    }

    /**
     * @param detail the limit name for {@link Rejection#LIMIT} ({@code rails}, {@code input cables},
     *               {@code output cables}, {@code cable wires}, {@code wires}, {@code bends}, {@code row blocks},
     *               {@code row terminals}, {@code rail terminals}, {@code busbars}, {@code coordinates}); otherwise a
     *               short technical hint (never shown as such), possibly empty
     */
    record Rejected(Rejection reason, String detail) implements CommandResult {
        public Rejected {
            Objects.requireNonNull(reason);
            Objects.requireNonNull(detail);
        }
    }

    default boolean ok() {
        return this instanceof Applied;
    }
}
