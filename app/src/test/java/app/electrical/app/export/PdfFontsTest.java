package app.electrical.app.export;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The font selection of the PDF export: printable text, runs, widths. */
class PdfFontsTest {

    private PDDocument document;
    private PdfFonts fonts;

    @BeforeEach
    void load() throws IOException {
        document = new PDDocument();
        fonts = PdfFonts.load(document);
    }

    @AfterEach
    void close() throws IOException {
        document.close();
    }

    @Test
    void latinAndCyrillicTextIsPrintedAsIs() {
        assertThat(fonts.printable("Щит 1 Panel", false)).isEqualTo("Щит 1 Panel");
    }

    @Test
    void whitespaceAndControlCharactersBecomeOneSpace() {
        assertThat(fonts.printable("a \n\t b\u0000c", false)).isEqualTo("a b c");
    }

    @Test
    void aCharacterNoFontHasIsReplacedByAQuestionMark() {
        assertThat(fonts.printable("ok 😀", false)).isEqualTo("ok ?");
    }

    @Test
    void symbolsOfTheFallbackFontsAreKept() {
        // arrows and comparison signs are in the Math subset, not in Noto Sans
        assertThat(fonts.printable("≤ →", false)).isEqualTo("≤ →");
    }

    @Test
    void textOfOneFontIsOneRunAndMixedTextIsSplit() {
        assertThat(fonts.runs("Panel", false)).hasSize(1);
        var runs = fonts.runs("a≤b", false);

        assertThat(runs).extracting(PdfFonts.Run::text).containsExactly("a", "≤", "b");
        assertThat(runs.get(0).font()).isSameAs(runs.get(2).font()).isNotSameAs(runs.get(1).font());
    }

    @Test
    void emptyTextHasNoRunsAndZeroWidth() throws IOException {
        assertThat(fonts.runs("", false)).isEmpty();
        assertThat(fonts.width("", false, 10)).isZero();
    }

    @Test
    void theBoldFontIsAnotherFontAndWiderTextIsWider() throws IOException {
        assertThat(fonts.of(true)).isNotSameAs(fonts.of(false));
        assertThat(fonts.width("WWWW", false, 10)).isGreaterThan(fonts.width("WW", false, 10));
        assertThat(fonts.width("WW", false, 20)).isEqualTo(fonts.width("WW", false, 10) * 2);
    }
}
