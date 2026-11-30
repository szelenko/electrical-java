package app.electrical.app.update;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A network-free {@link Transport}: texts and file bodies by URI, and a record of what was asked for. */
final class FakeTransport implements Transport {

    final Map<String, String> texts = new HashMap<>();
    final Map<String, byte[]> files = new HashMap<>();
    final List<String> requested = new ArrayList<>();
    long lastExpectedSize = -1;
    /** When set, the download stops after the first chunk with this failure. */
    IOException failAfterPartial;

    @Override
    public String fetchText(URI uri) throws IOException {
        requested.add(uri.toString());
        String text = texts.get(uri.toString());
        if (text == null) {
            throw new UpdateException(UpdateException.Kind.BAD_RESPONSE, "HTTP 404");
        }
        return text;
    }

    @Override
    public void download(URI uri, Path target, long expectedSize, DownloadProgress progress) throws IOException {
        requested.add(uri.toString());
        lastExpectedSize = expectedSize;
        byte[] body = files.get(uri.toString());
        if (body == null) {
            throw new UpdateException(UpdateException.Kind.BAD_RESPONSE, "HTTP 404");
        }
        if (progress.cancelled()) {
            Files.write(target, new byte[] {1});
            throw new UpdateException(UpdateException.Kind.CANCELLED, "Cancelled");
        }
        Files.write(target, body);
        progress.update(body.length, body.length);
        if (failAfterPartial != null) {
            throw failAfterPartial;
        }
        if (expectedSize > 0 && body.length != expectedSize) {
            throw new UpdateException(UpdateException.Kind.BAD_RESPONSE, "The file is incomplete: " + body.length + " bytes");
        }
    }
}
