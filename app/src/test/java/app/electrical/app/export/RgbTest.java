package app.electrical.app.export;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class RgbTest {

    @Test
    void aLongHexColourIsSplitIntoUnitComponents() {
        assertThat(Rgb.of("#ff8000")).isEqualTo(new Rgb(1f, 128 / 255f, 0f));
    }

    @Test
    void aShortHexColourIsExpandedPerDigit() {
        assertThat(Rgb.of("#f80")).isEqualTo(Rgb.of("#ff8800"));
    }

    @Test
    void theHashIsOptional() {
        assertThat(Rgb.of("1a1a1a")).isEqualTo(Rgb.of("#1a1a1a"));
    }

    @Test
    void anIntegerColourUsesTheLowThreeBytes() {
        assertThat(Rgb.of(0x0000ff)).isEqualTo(new Rgb(0f, 0f, 1f));
        assertThat(Rgb.BLACK).isEqualTo(Rgb.of(0));
    }

    @Test
    void aNonHexColourIsRefused() {
        assertThatThrownBy(() -> Rgb.of("#zzz")).isInstanceOf(NumberFormatException.class);
        assertThatThrownBy(() -> Rgb.of("")).isInstanceOf(NumberFormatException.class);
    }
}
