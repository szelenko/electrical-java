package app.electrical.app.update;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.file.AccessDeniedException;
import java.util.Locale;

/** Which localised text (key {@code update.error.<name>}) describes a failure of the update, and the technical reason for it. */
final class UpdateErrors {

    private UpdateErrors() {
    }

    /** The name after {@code update.error.}; {@code failed} (with the reason) when nothing more specific is known. */
    static String name(Throwable failure) {
        if (failure instanceof UpdateException update) {
            return update.kind().name().toLowerCase(Locale.ROOT);
        }
        if (failure instanceof AccessDeniedException) {
            return "access_denied";
        }
        if (failure instanceof ConnectException || failure instanceof UnknownHostException
                || failure instanceof HttpConnectTimeoutException || failure instanceof UnresolvedAddressException) {
            return "connect_failed";
        }
        if (failure instanceof HttpTimeoutException || failure instanceof SocketTimeoutException) {
            return "timeout";
        }
        return "failed";
    }

    /** The message of the failure, or its class name when it has none. */
    static String reason(Throwable failure) {
        String message = failure.getMessage();
        return message == null || message.isBlank() ? failure.getClass().getSimpleName() : message;
    }
}
