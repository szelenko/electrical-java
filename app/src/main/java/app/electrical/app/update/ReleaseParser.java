package app.electrical.app.update;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Reads the JSON of {@code GET /repos/{owner}/{repo}/releases/latest} (the fields used only; others are ignored). */
public final class ReleaseParser {

    /** The only place asset and checksum files are downloaded from. */
    static final String DOWNLOAD_PREFIX = "https://github.com/szelenko/electrical-java/releases/download/";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ReleaseParser() {
    }

    /**
     * The release in {@code json}; empty for a draft, a pre-release or a tag that is not {@code vX.Y.Z}, or when there
     * is no usable page URL (https only).
     *
     * @throws IOException when the text is not a JSON object
     */
    public static Optional<Release> parse(String json) throws IOException {
        JsonNode root = MAPPER.readTree(json);
        if (root == null || !root.isObject()) {
            throw new IOException("The release is not a JSON object");
        }
        if (root.path("draft").asBoolean(false) || root.path("prerelease").asBoolean(false)) {
            return Optional.empty();
        }
        String tag = root.path("tag_name").asText("");
        Optional<SemVer> version = SemVer.parse(tag);
        String pageUrl = root.path("html_url").asText("");
        if (version.isEmpty() || !isHttps(pageUrl)) {
            return Optional.empty();
        }
        Map<String, Release.Asset> assets = new LinkedHashMap<>();
        for (JsonNode asset : root.path("assets")) {
            String name = asset.path("name").asText("");
            String url = asset.path("browser_download_url").asText("");
            // only files of this project's releases are downloaded, whatever the JSON says
            if (!name.isEmpty() && url.startsWith(DOWNLOAD_PREFIX) && url.length() > DOWNLOAD_PREFIX.length() && isUri(url)) {
                assets.put(name, new Release.Asset(url, Math.max(0, asset.path("size").asLong(0))));
            }
        }
        return Optional.of(new Release(version.get(), tag, pageUrl, root.path("body").asText(""), assets));
    }

    private static boolean isUri(String url) {
        try {
            java.net.URI.create(url);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Only https links are followed or opened. */
    static boolean isHttps(String url) {
        return url.startsWith("https://") && url.length() > "https://".length();
    }
}
