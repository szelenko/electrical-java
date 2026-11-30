package app.electrical.app.update;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.electrical.app.update.UpdateException.Kind;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UpdateDownloadTest {

    private static final String BASE = "https://github.com/szelenko/electrical-java/releases/download/v1.2.3/";
    private static final String NAME = "electrical_1.2.3_amd64.deb";
    private static final byte[] BODY = "package-bytes".getBytes(StandardCharsets.UTF_8);

    @TempDir
    Path dir;

    private FakeTransport transport;

    @BeforeEach
    void setUp() {
        transport = new FakeTransport();
        transport.files.put(BASE + NAME, BODY);
        transport.texts.put(BASE + "SHA256SUMS.txt", sha(BODY) + "  " + NAME + "\n");
    }

    private static String sha(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Release release(long size, boolean withSums, boolean withAsset) {
        Map<String, Release.Asset> assets = new java.util.LinkedHashMap<>();
        if (withAsset) {
            assets.put(NAME, new Release.Asset(BASE + NAME, size));
        }
        if (withSums) {
            assets.put("SHA256SUMS.txt", new Release.Asset(BASE + "SHA256SUMS.txt", 0));
        }
        return new Release(new SemVer(1, 2, 3), "v1.2.3", "https://github.com/x", "", assets);
    }

    private Path fetch(Release release, DownloadProgress progress) throws IOException {
        return UpdateDownload.fetch(release, InstallType.DEB, transport, dir, progress);
    }

    @Test
    void aVerifiedFileIsReturnedAndKept() throws IOException {
        Path file = fetch(release(BODY.length, true, true), DownloadProgress.NONE);

        assertThat(file).isEqualTo(dir.resolve(NAME)).hasBinaryContent(BODY);
        assertThat(transport.lastExpectedSize).isEqualTo(BODY.length);
    }

    @Test
    void aChecksumMismatchDeletesTheFile() {
        transport.texts.put(BASE + "SHA256SUMS.txt", "0".repeat(64) + "  " + NAME + "\n");

        assertThatThrownBy(() -> fetch(release(BODY.length, true, true), DownloadProgress.NONE))
                .isInstanceOfSatisfying(UpdateException.class, e -> assertThat(e.kind()).isEqualTo(Kind.CHECKSUM_MISMATCH));
        assertThat(dir.resolve(NAME)).doesNotExist();
    }

    @Test
    void aReleaseWithoutTheFileForThisInstallationIsRefused() {
        assertThatThrownBy(() -> fetch(release(0, true, false), DownloadProgress.NONE))
                .isInstanceOfSatisfying(UpdateException.class, e -> assertThat(e.kind()).isEqualTo(Kind.NO_ASSET));
        assertThat(transport.requested).isEmpty();
    }

    @Test
    void anInstallationThatIsNotUpdatedByDownloadHasNoAsset() {
        assertThatThrownBy(() -> UpdateDownload.fetch(release(0, true, true), InstallType.OTHER, transport, dir, DownloadProgress.NONE))
                .isInstanceOfSatisfying(UpdateException.class, e -> assertThat(e.kind()).isEqualTo(Kind.NO_ASSET));
    }

    @Test
    void aReleaseWithoutTheChecksumListIsRefusedBeforeDownloading() {
        assertThatThrownBy(() -> fetch(release(0, false, true), DownloadProgress.NONE))
                .isInstanceOfSatisfying(UpdateException.class, e -> assertThat(e.kind()).isEqualTo(Kind.NO_CHECKSUM));
        assertThat(transport.requested).isEmpty();
    }

    @Test
    void aChecksumListThatDoesNotNameTheFileIsRefusedBeforeDownloading() {
        transport.texts.put(BASE + "SHA256SUMS.txt", sha(BODY) + "  other.deb\n");

        assertThatThrownBy(() -> fetch(release(0, true, true), DownloadProgress.NONE))
                .isInstanceOfSatisfying(UpdateException.class, e -> assertThat(e.kind()).isEqualTo(Kind.NO_CHECKSUM));
        assertThat(transport.requested).containsExactly(BASE + "SHA256SUMS.txt");
    }

    @Test
    void aCancelledDownloadLeavesNoFile() {
        DownloadProgress cancelled = new DownloadProgress() {
            @Override
            public void update(long done, long total) {
            }

            @Override
            public boolean cancelled() {
                return true;
            }
        };

        assertThatThrownBy(() -> fetch(release(BODY.length, true, true), cancelled))
                .isInstanceOfSatisfying(UpdateException.class, e -> assertThat(e.kind()).isEqualTo(Kind.CANCELLED));
        assertThat(dir.resolve(NAME)).doesNotExist();
    }

    @Test
    void aBodyOfTheWrongSizeFailsAndLeavesNoFile() {
        assertThatThrownBy(() -> fetch(release(BODY.length + 10, true, true), DownloadProgress.NONE))
                .isInstanceOfSatisfying(UpdateException.class, e -> assertThat(e.kind()).isEqualTo(Kind.BAD_RESPONSE));
        assertThat(dir.resolve(NAME)).doesNotExist();
    }

    @Test
    void aFailureAfterPartOfTheBodyLeavesNoFile() {
        transport.failAfterPartial = new IOException("connection reset");

        assertThatThrownBy(() -> fetch(release(BODY.length, true, true), DownloadProgress.NONE))
                .hasMessage("connection reset");
        assertThat(dir.resolve(NAME)).doesNotExist();
    }

    @Test
    void progressIsReported() throws IOException {
        long[] seen = {-1, -1};

        fetch(release(BODY.length, true, true), new DownloadProgress() {
            @Override
            public void update(long done, long total) {
                seen[0] = done;
                seen[1] = total;
            }

            @Override
            public boolean cancelled() {
                return false;
            }
        });

        assertThat(seen).containsExactly(BODY.length, BODY.length);
        assertThat(Files.exists(dir.resolve(NAME))).isTrue();
    }
}
