package app.electrical.app.update;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class SemVerTest {

    @Test
    void aPlainAndAPrefixedVersionAreParsed() {
        assertThat(SemVer.parse("1.2.3")).contains(new SemVer(1, 2, 3));
        assertThat(SemVer.parse("v10.0.7")).contains(new SemVer(10, 0, 7));
        assertThat(SemVer.parse("  v0.1.0\n")).contains(new SemVer(0, 1, 0));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "1.2", "1", "1.2.3.4", "v1.2.3-rc1", "1.2.3+build", "1.2.x", "V1.2.3", "vv1.2.3", "01.2.3",
            "1.02.3", "1.2.-3", "a.b.c", "1.2.3 4", "9999999999.0.0"})
    void anythingButMajorMinorPatchIsNotAVersion(String text) {
        assertThat(SemVer.parse(text)).isEmpty();
    }

    @Test
    void versionsAreOrderedNumericallyNotAsText() {
        assertThat(new SemVer(1, 10, 0)).isGreaterThan(new SemVer(1, 9, 9));
        assertThat(new SemVer(2, 0, 0)).isGreaterThan(new SemVer(1, 99, 99));
        assertThat(new SemVer(1, 2, 10)).isGreaterThan(new SemVer(1, 2, 9));
        assertThat(new SemVer(1, 2, 3)).isEqualByComparingTo(new SemVer(1, 2, 3));
        assertThat(Stream.of("1.10.0", "1.9.9", "1.2.0").map(v -> SemVer.parse(v).orElseThrow()).sorted().map(SemVer::toString))
                .containsExactly("1.2.0", "1.9.9", "1.10.0");
    }

    @Test
    void toStringHasNoPrefix() {
        assertThat(SemVer.parse("v3.4.5").orElseThrow()).hasToString("3.4.5");
    }

    @Test
    void aNegativePartIsRejected() {
        assertThatThrownBy(() -> new SemVer(-1, 0, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
