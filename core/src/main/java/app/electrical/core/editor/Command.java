package app.electrical.core.editor;

import app.electrical.core.model.PanelContent;

/** An editor command: a pure function from a panel to the edited panel (or a rejection). */
@FunctionalInterface
public interface Command {

    CommandResult apply(PanelContent content);

    /** A command that always refuses with {@code reason}. */
    static Command rejecting(Rejection reason) {
        return content -> new CommandResult.Rejected(reason, "");
    }
}
