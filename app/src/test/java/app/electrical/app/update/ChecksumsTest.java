package app.electrical.app.update;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChecksumsTest {

    private static final String A = "a".repeat(64);
    private static final String B = "0123456789abcdef".repeat(4);

    @TempDir
    Path dir;

    @Test
    void theTextAndBinaryFormatsAreBothRead() {
        String text = A + "  one.deb\n" + B + " *two.exe\n";

        assertThat(Checksums.find(text, "one.deb")).contains(A);
        assertThat(Checksums.find(text, "two.exe")).contains(B);
    }

    @Test
    void anUpperCaseHashIsReturnedLowerCase() {
        assertThat(Checksums.find(A.toUpperCase() + "  f\n", "f")).contains(A);
    }

    @Test
    void windowsLineEndingsAndBlankLinesAreTolerated() {
        assertThat(Checksums.find("\r\n" + A + "  f\r\n\r\n", "f")).contains(A);
    }

    @Test
    void anUnlistedFileIsNotFound() {
        assertThat(Checksums.find(A + "  one.deb\n", "other.deb")).isEmpty();
        assertThat(Checksums.find("", "one.deb")).isEmpty();
        assertThat(Checksums.find(A + "  one.deb.sig\n", "one.deb")).isEmpty();
    }

    @Test
    void malformedLinesAreSkipped() {
        String shortHash = "a".repeat(63);
        String longHash = "a".repeat(65);
        String notHex = "g".repeat(64);

        assertThat(Checksums.find(shortHash + "  f\n", "f")).isEmpty();
        assertThat(Checksums.find(longHash + "  f\n", "f")).isEmpty();
        assertThat(Checksums.find(notHex + "  f\n", "f")).isEmpty();
        assertThat(Checksums.find(A + "f\n", "f")).isEmpty();
        assertThat(Checksums.find("# comment\n" + A + "  f\n", "f")).contains(A);
    }

    @Test
    void sha256OfAFileIsTheKnownDigest() throws IOException {
        Path file = dir.resolve("abc");
        Files.write(file, "abc".getBytes(StandardCharsets.US_ASCII));

        assertThat(Checksums.sha256(file)).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void sha256OfAnEmptyFileIsTheKnownDigest() throws IOException {
        Path file = dir.resolve("empty");
        Files.write(file, new byte[0]);

        assertThat(Checksums.sha256(file)).isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
    }

    @Test
    void sha256OfAMissingFileFails() {
        assertThatThrownBy(() -> Checksums.sha256(dir.resolve("none"))).isInstanceOf(NoSuchFileException.class);
    }
}
