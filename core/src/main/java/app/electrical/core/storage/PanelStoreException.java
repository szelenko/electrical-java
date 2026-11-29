package app.electrical.core.storage;

import app.electrical.core.validation.Violation;
import java.nio.file.FileSystemException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** A storage operation was refused or failed; {@link #kind()} says why. Never thrown for invalid user data otherwise. */
public final class PanelStoreException extends Exception {

    private static final long serialVersionUID = 1L;

    /** Why the operation failed. */
    public enum Kind {
        /** Another panel that is not in the trash already has this name (trimmed, case-insensitive). */
        NAME_CONFLICT,
        /** No panel with this id. */
        NOT_FOUND,
        /** The operation needs an active panel, this one is in the trash. */
        IN_TRASH,
        /** The operation needs a panel in the trash, this one is active. */
        NOT_IN_TRASH,
        /** The name or the content has violations; see {@link #violations()}. */
        INVALID,
        /** The panel file cannot be loaded; see {@link #reason()}. */
        UNREADABLE,
        /** An I/O error; see {@link #operation()} and {@link #detail()}. */
        IO,
        /** Another instance already uses this data directory. */
        ALREADY_RUNNING
    }

    /** What was being done when an {@link Kind#IO} failure happened (the app localises it). */
    public enum Operation { OPEN, LIST, WRITE, DELETE }

    private final Kind kind;
    private final transient List<Violation> violations;
    private final UnreadableReason reason;
    private final Operation operation;
    private final String detail;

    private PanelStoreException(Kind kind, String message, List<Violation> violations, UnreadableReason reason,
                                Operation operation, String detail, Throwable cause) {
        super(message, cause);
        this.kind = Objects.requireNonNull(kind);
        this.violations = List.copyOf(violations);
        this.reason = reason;
        this.operation = operation;
        this.detail = detail;
    }

    static PanelStoreException of(Kind kind, String message) {
        return new PanelStoreException(kind, message, List.of(), null, null, "", null);
    }

    static PanelStoreException invalid(List<Violation> violations) {
        return new PanelStoreException(Kind.INVALID, "The panel has " + violations.size() + " violation(s).",
                violations, null, null, "", null);
    }

    static PanelStoreException unreadable(UnreadableReason reason, String message, Throwable cause) {
        return new PanelStoreException(Kind.UNREADABLE, message, List.of(), reason, null, "", cause);
    }

    /** {@code detail} is only the path and the OS reason (see {@link #detail(Path, Throwable)}), no sentence. */
    static PanelStoreException io(Operation operation, String detail, Throwable cause) {
        return new PanelStoreException(Kind.IO, "I/O error (" + operation + "): " + detail, List.of(), null,
                operation, detail, cause);
    }

    /** The path, followed by the OS reason in parentheses when the cause has one; never "null". */
    static String detail(Path path, Throwable cause) {
        String reason = null;
        if (cause instanceof FileSystemException e) {
            reason = e.getReason();
        } else if (cause != null) {
            reason = cause.getMessage();
        }
        return reason == null || reason.isBlank() ? path.toString() : path + " (" + reason + ")";
    }

    public Kind kind() {
        return kind;
    }

    /** The violations of an {@link Kind#INVALID} failure, empty otherwise. */
    public List<Violation> violations() {
        return violations;
    }

    /** The operation of an {@link Kind#IO} failure, empty otherwise. */
    public Optional<Operation> operation() {
        return Optional.ofNullable(operation);
    }

    /** Path and OS reason of an {@link Kind#IO} failure; empty string otherwise. */
    public String detail() {
        return detail;
    }

    /** The reason of an {@link Kind#UNREADABLE} failure, empty otherwise. */
    public Optional<UnreadableReason> reason() {
        return Optional.ofNullable(reason);
    }
}
