package app.electrical.core.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PanelNamesTest {

    @Test
    void trimsSurroundingAsciiWhitespace() {
        assertThat(PanelNames.normalize("  \tЩит 1\r\n")).isEqualTo("Щит 1");
    }

    @Test
    void trimsNulAndVerticalTabLikeTheOnlineRule() {
        assertThat(PanelNames.normalize("\0\u000Ba\u000B\0")).isEqualTo("a");
    }

    @Test
    void keepsInnerWhitespace() {
        assertThat(PanelNames.normalize(" a  b ")).isEqualTo("a  b");
    }

    @Test
    void doesNotTrimNoBreakSpace() {
        assertThat(PanelNames.normalize(" a")).isEqualTo(" a");
    }

    @Test
    void blankNameNormalisesToEmpty() {
        assertThat(PanelNames.normalize(" \t ")).isEmpty();
    }

    @Test
    void normalisesToNfc() {
        assertThat(PanelNames.normalize("é")).isEqualTo("é");
    }

    @Test
    void uniquenessKeyIgnoresCaseAndSurroundingWhitespace() {
        assertThat(PanelNames.uniquenessKey(" ЩИТ 1 ")).isEqualTo(PanelNames.uniquenessKey("щит 1"));
    }

    @Test
    void uniquenessKeyIgnoresUnicodeNormalForm() {
        assertThat(PanelNames.uniquenessKey("É")).isEqualTo(PanelNames.uniquenessKey("é"));
    }

    @Test
    void differentNamesHaveDifferentKeys() {
        assertThat(PanelNames.uniquenessKey("Щит 1")).isNotEqualTo(PanelNames.uniquenessKey("Щит 2"));
        assertThat(PanelNames.uniquenessKey("a b")).isNotEqualTo(PanelNames.uniquenessKey("a  b"));
    }
}
