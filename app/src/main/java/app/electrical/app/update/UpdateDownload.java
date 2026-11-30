package app.electrical.app.update;

import app.electrical.app.update.UpdateException.Kind;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

/** Downloads the release file of an installation type and verifies it against {@code SHA256SUMS.txt} of the same release. */
public final class UpdateDownload {

    public static final String CHECKSUM_ASSET = "SHA256SUMS.txt";

    private UpdateDownload() {
    }

    /**
     * Downloads the asset of {@code type} into {@code directory} and verifies it. A file that fails the check (or the
     * download) is deleted.
     *
     * @return the verified file
     * @throws UpdateException no asset or checksum, a mismatch, or a cancelled download
     * @throws IOException     any other failure
     */
    public static Path fetch(Release release, InstallType type, Transport transport, Path directory, DownloadProgress progress)
            throws IOException {
        String name = type.assetName(release.version())
                .orElseThrow(() -> new UpdateException(Kind.NO_ASSET, "This installation is not updated by a download"));
        Release.Asset asset = release.asset(name).orElseThrow(() -> new UpdateException(Kind.NO_ASSET, "The release has no " + name));
        Release.Asset sums = release.asset(CHECKSUM_ASSET)
                .orElseThrow(() -> new UpdateException(Kind.NO_CHECKSUM, "The release has no " + CHECKSUM_ASSET));
        String expected = Checksums.find(transport.fetchText(URI.create(sums.url())), name)
                .orElseThrow(() -> new UpdateException(Kind.NO_CHECKSUM, CHECKSUM_ASSET + " does not list " + name));
        Path file = directory.resolve(name);
        try {
            transport.download(URI.create(asset.url()), file, asset.size(), progress);
            if (!expected.equals(Checksums.sha256(file))) {
                throw new UpdateException(Kind.CHECKSUM_MISMATCH, "The checksum of " + name + " does not match");
            }
            return file;
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(file);
            throw e;
        }
    }
}
