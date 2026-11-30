package app.electrical.app.update;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;

/** {@code SHA256SUMS.txt} (the {@code sha256sum} format: {@code <64 hex>  <name>}, binary mode {@code *<name>}) and SHA-256 of files. */
public final class Checksums {

    private static final int BUFFER = 64 * 1024;

    private Checksums() {
    }

    /** The lower-case hex SHA-256 listed for {@code fileName} in {@code text}, or empty when the file is not listed. */
    public static Optional<String> find(String text, String fileName) {
        for (String line : text.split("\\R")) {
            String entry = line.strip();
            int gap = entry.indexOf(' ');
            if (gap != 64) {
                continue;
            }
            String hash = entry.substring(0, gap).toLowerCase(Locale.ROOT);
            String name = entry.substring(gap).strip();
            if (name.startsWith("*")) {
                name = name.substring(1);
            }
            if (name.equals(fileName) && hash.matches("[0-9a-f]{64}")) {
                return Optional.of(hash);
            }
        }
        return Optional.empty();
    }

    /** The lower-case hex SHA-256 of the file. */
    public static String sha256(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[BUFFER];
            for (int read = in.read(buffer); read >= 0; read = in.read(buffer)) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }
}
