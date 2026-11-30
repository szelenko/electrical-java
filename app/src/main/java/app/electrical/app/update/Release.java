package app.electrical.app.update;

import java.util.Map;
import java.util.Optional;

/**
 * A published release: its version, the page of the release, the notes (plain text, may be empty) and every asset
 * (download URL and size) by file name.
 */
public record Release(SemVer version, String tag, String pageUrl, String notes, Map<String, Asset> assets) {

    /** A downloadable file of the release; {@code size} is in bytes (0 when GitHub did not say). */
    public record Asset(String url, long size) {
    }

    public Release {
        assets = Map.copyOf(assets);
    }

    /** The asset {@code name}. */
    public Optional<Asset> asset(String name) {
        return Optional.ofNullable(assets.get(name));
    }
}
