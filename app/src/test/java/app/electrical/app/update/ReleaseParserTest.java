package app.electrical.app.update;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ReleaseParserTest {

    private static final String BASE = "https://github.com/szelenko/electrical-java/releases/download/v1.2.3/";

    private static String json(String tag, String extra, String assets) {
        return "{\"tag_name\":\"" + tag + "\",\"html_url\":\"https://github.com/szelenko/electrical-java/releases/tag/" + tag
                + "\"" + extra + ",\"assets\":[" + assets + "]}";
    }

    private static String asset(String name, String url, String size) {
        return "{\"name\":\"" + name + "\",\"browser_download_url\":\"" + url + "\"" + size + "}";
    }

    @Test
    void aNormalReleaseIsParsedWithNotesAndAssets() throws IOException {
        String text = json("v1.2.3", ",\"body\":\"Notes\\nline\",\"draft\":false,\"prerelease\":false",
                asset("a.deb", BASE + "a.deb", ",\"size\":1234") + "," + asset("SHA256SUMS.txt", BASE + "SHA256SUMS.txt", ""));

        Release release = ReleaseParser.parse(text).orElseThrow();

        assertThat(release.version()).isEqualTo(new SemVer(1, 2, 3));
        assertThat(release.tag()).isEqualTo("v1.2.3");
        assertThat(release.pageUrl()).isEqualTo("https://github.com/szelenko/electrical-java/releases/tag/v1.2.3");
        assertThat(release.notes()).isEqualTo("Notes\nline");
        assertThat(release.asset("a.deb")).contains(new Release.Asset(BASE + "a.deb", 1234));
        assertThat(release.asset("SHA256SUMS.txt").orElseThrow().size()).isZero();
        assertThat(release.asset("missing")).isEmpty();
    }

    @Test
    void aDraftOrAPrereleaseIsIgnored() throws IOException {
        assertThat(ReleaseParser.parse(json("v1.2.3", ",\"draft\":true", ""))).isEmpty();
        assertThat(ReleaseParser.parse(json("v1.2.3", ",\"prerelease\":true", ""))).isEmpty();
    }

    @Test
    void aTagThatIsNotAVersionIsIgnored() throws IOException {
        assertThat(ReleaseParser.parse(json("nightly", "", ""))).isEmpty();
        assertThat(ReleaseParser.parse(json("v1.2", "", ""))).isEmpty();
        assertThat(ReleaseParser.parse(json("v1.2.3-rc1", "", ""))).isEmpty();
    }

    @Test
    void aMissingBodyMeansEmptyNotes() throws IOException {
        assertThat(ReleaseParser.parse(json("v1.2.3", "", "")).orElseThrow().notes()).isEmpty();
        assertThat(ReleaseParser.parse(json("v1.2.3", ",\"body\":null", "")).orElseThrow().notes()).isEmpty();
    }

    @Test
    void aReleaseWithoutAnHttpsPageIsIgnored() throws IOException {
        assertThat(ReleaseParser.parse("{\"tag_name\":\"v1.2.3\",\"html_url\":\"http://github.com/x\"}")).isEmpty();
        assertThat(ReleaseParser.parse("{\"tag_name\":\"v1.2.3\"}")).isEmpty();
    }

    @Test
    void assetsOutsideTheReleaseDownloadAddressAreDropped() throws IOException {
        String assets = String.join(",",
                asset("evil.deb", "https://evil.example.com/evil.deb", ""),
                asset("http.deb", "http://github.com/szelenko/electrical-java/releases/download/v1/http.deb", ""),
                asset("other.deb", "https://github.com/other/repo/releases/download/v1/other.deb", ""),
                asset("prefix.deb", "https://github.com/szelenko/electrical-java/releases/download", ""),
                asset("empty.deb", "https://github.com/szelenko/electrical-java/releases/download/", ""),
                asset("lookalike.deb", "https://github.com.evil.example/szelenko/electrical-java/releases/download/x", ""),
                asset("", BASE + "noname", ""),
                asset("good.deb", BASE + "good.deb", ",\"size\":5"));

        Release release = ReleaseParser.parse(json("v1.2.3", "", assets)).orElseThrow();

        assertThat(release.assets()).containsOnlyKeys("good.deb");
    }

    @Test
    void aNegativeAssetSizeBecomesUnknown() throws IOException {
        Release release = ReleaseParser.parse(json("v1.2.3", "", asset("a", BASE + "a", ",\"size\":-7"))).orElseThrow();

        assertThat(release.asset("a").orElseThrow().size()).isZero();
    }

    @Test
    void textThatIsNotAJsonObjectFails() {
        assertThatThrownBy(() -> ReleaseParser.parse("[1,2]")).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> ReleaseParser.parse("{not json")).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> ReleaseParser.parse("")).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> ReleaseParser.parse("\"text\"")).isInstanceOf(IOException.class);
    }

    @Test
    void onlyHttpsLinksAreAccepted() {
        assertThat(ReleaseParser.isHttps("https://x")).isTrue();
        assertThat(ReleaseParser.isHttps("https://")).isFalse();
        assertThat(ReleaseParser.isHttps("http://x")).isFalse();
        assertThat(Optional.of(ReleaseParser.isHttps("javascript:alert(1)"))).contains(false);
    }
}
