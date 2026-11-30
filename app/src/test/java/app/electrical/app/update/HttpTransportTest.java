package app.electrical.app.update;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.electrical.app.update.UpdateException.Kind;
import java.net.URI;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Only what needs no TLS server: the transport speaks https only, so statuses, the size cap and the Content-Length check
 * (which need a real https endpoint) are not covered here.
 */
class HttpTransportTest {

    @TempDir
    Path dir;

    @Test
    void aPlainHttpAddressIsRefusedForTexts() {
        assertThatThrownBy(() -> new HttpTransport("1.0.0").fetchText(URI.create("http://127.0.0.1:1/x")))
                .isInstanceOfSatisfying(UpdateException.class, e -> assertThat(e.kind()).isEqualTo(Kind.BAD_RESPONSE));
    }

    @Test
    void aPlainHttpAddressIsRefusedForDownloadsAndNothingIsWritten() {
        Path target = dir.resolve("file");

        assertThatThrownBy(() -> new HttpTransport("").download(URI.create("http://127.0.0.1:1/x"), target, 0, DownloadProgress.NONE))
                .isInstanceOfSatisfying(UpdateException.class, e -> assertThat(e.kind()).isEqualTo(Kind.BAD_RESPONSE));
        assertThat(target).doesNotExist();
    }

    @Test
    void otherSchemesAreRefused() {
        assertThatThrownBy(() -> new HttpTransport("1").fetchText(URI.create("file:///etc/passwd")))
                .isInstanceOfSatisfying(UpdateException.class, e -> assertThat(e.kind()).isEqualTo(Kind.BAD_RESPONSE));
        assertThatThrownBy(() -> new HttpTransport("1").fetchText(URI.create("/relative")))
                .isInstanceOf(UpdateException.class);
    }
}
