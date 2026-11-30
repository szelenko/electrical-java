package app.electrical.app.update;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;

/** The network seen by the update logic: two operations, so the logic can be run against a fake. */
public interface Transport {

    /** The body of {@code uri} as text (small documents: the release JSON and the checksum list). */
    String fetchText(URI uri) throws IOException;

    /**
     * Saves the body of {@code uri} to {@code target}, reporting progress. {@code expectedSize} is the size announced by the
     * release (0 = unknown); a body of another size is an error. Throws
     * {@link UpdateException} with {@link UpdateException.Kind#CANCELLED} when {@link DownloadProgress#cancelled()}
     * turns true. A partly written file may remain on a failure; the caller removes it.
     */
    void download(URI uri, Path target, long expectedSize, DownloadProgress progress) throws IOException;
}
