package app.electrical.app.panels;

import app.electrical.app.i18n.Messages;
import app.electrical.core.storage.PanelStoreException;
import app.electrical.core.storage.UnreadableReason;
import java.util.stream.Collectors;

/** User-facing texts of storage failures. */
public final class StoreErrors {

    private StoreErrors() {
    }

    public static String describe(Messages messages, Throwable error) {
        if (error instanceof IllegalStateException) {
            return messages.get("errors.dataDirectory");
        }
        if (!(error instanceof PanelStoreException e)) {
            return messages.get("errors.api.default");
        }
        return switch (e.kind()) {
            case NAME_CONFLICT -> messages.get("errors.api.panel_name_conflict");
            case NOT_FOUND -> messages.get("panels.view.notFound");
            case IN_TRASH -> messages.get("panels.view.inTrash");
            case NOT_IN_TRASH -> messages.get("errors.api.panel_not_in_trash");
            case INVALID -> e.violations().isEmpty()
                    ? messages.get("errors.api.validation")
                    : e.violations().stream().map(messages::describe).distinct().collect(Collectors.joining(" "));
            case UNREADABLE -> unreadable(messages, e.reason().orElse(UnreadableReason.IO_ERROR));
            case ALREADY_RUNNING -> messages.get("errors.alreadyRunning");
            case IO -> messages.get("errors.io." + e.operation().orElse(PanelStoreException.Operation.WRITE).name().toLowerCase(java.util.Locale.ROOT),
                    "detail", e.detail());
        };
    }

    public static String unreadable(Messages messages, UnreadableReason reason) {
        return messages.get(switch (reason) {
            case NEWER_VERSION -> "errors.unreadable.newerVersion";
            case UNSUPPORTED_VERSION -> "errors.unreadable.unsupportedVersion";
            case INVALID_FORMAT -> "errors.unreadable.invalidFormat";
            case ID_MISMATCH -> "errors.unreadable.idMismatch";
            case TOO_LARGE -> "errors.unreadable.tooLarge";
            case IO_ERROR -> "errors.unreadable.ioError";
        });
    }
}
