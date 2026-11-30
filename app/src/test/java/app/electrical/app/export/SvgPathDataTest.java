package app.electrical.app.export;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.junit.jupiter.api.Test;

/** The icon path interpreter: every command emits PDF path operators; malformed data is an IOException. */
class SvgPathDataTest {

    /** Runs the path data through a real content stream and returns the content stream text. */
    private static String operators(String data) throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
                SvgPathData.append(cs, data);
            }
            return new String(page.getContents().readAllBytes(), StandardCharsets.US_ASCII);
        }
    }

    private static long count(String text, String operator) {
        return text.lines().filter(line -> line.endsWith(" " + operator) || line.equals(operator)).count();
    }

    @Test
    void moveLineAndCloseProduceMoveLineAndClosePathOperators() throws IOException {
        String out = operators("M 0 0 L 10 0 L 10 10 Z");

        assertThat(count(out, "m")).isEqualTo(1);
        assertThat(count(out, "l")).isEqualTo(2);
        assertThat(count(out, "h")).isEqualTo(1);
        assertThat(out).contains("10 10 l");
    }

    @Test
    void relativeCommandsAreOffsetByTheCurrentPoint() throws IOException {
        String out = operators("M 5 5 l 10 0 h 5 v 5");

        assertThat(out).contains("15 5 l").contains("20 5 l").contains("20 10 l");
    }

    @Test
    void horizontalAndVerticalAbsoluteCommandsKeepTheOtherCoordinate() throws IOException {
        String out = operators("M 1 2 H 9 V 7");

        assertThat(out).contains("9 2 l").contains("9 7 l");
    }

    @Test
    void extraPairsAfterMoveAreImplicitLines() throws IOException {
        String out = operators("M 0 0 4 4 8 0");

        assertThat(count(out, "m")).isEqualTo(1);
        assertThat(count(out, "l")).isEqualTo(2);
    }

    @Test
    void cubicAndSmoothCubicProduceCurves() throws IOException {
        String out = operators("M 0 0 C 1 1 2 1 3 0 S 5 -1 6 0 s 1 1 2 0");

        assertThat(count(out, "c")).isEqualTo(3);
    }

    @Test
    void aSmoothCubicWithoutAPreviousCurveStartsAtTheCurrentPoint() throws IOException {
        String out = operators("M 2 2 S 4 4 6 2");

        assertThat(out).contains("2 2 4 4 6 2 c");
    }

    @Test
    void quadraticAndSmoothQuadraticAreConvertedToCubics() throws IOException {
        String out = operators("M 0 0 Q 3 3 6 0 T 12 0 q 1 1 2 0 t 2 0");

        assertThat(count(out, "c")).isEqualTo(4);
    }

    @Test
    void aQuarterArcIsOneCurveAndEndsAtTheTarget() throws IOException {
        String out = operators("M 10 0 A 10 10 0 0 1 0 10");

        assertThat(count(out, "c")).isEqualTo(1);
        assertThat(out).contains("0 10 c");
    }

    @Test
    void aHalfArcIsSplitIntoSegments() throws IOException {
        String out = operators("M 0 0 A 5 5 0 1 1 10 0");

        assertThat(count(out, "c")).isGreaterThanOrEqualTo(2);
    }

    @Test
    void anArcWithAZeroRadiusIsAStraightLine() throws IOException {
        String out = operators("M 0 0 a 0 5 0 0 1 10 0");

        assertThat(count(out, "c")).isZero();
        assertThat(out).contains("10 0 l");
    }

    @Test
    void anArcToTheSamePointIsSkippedAsALine() throws IOException {
        String out = operators("M 3 3 A 5 5 0 0 1 3 3");

        assertThat(count(out, "c")).isZero();
    }

    @Test
    void tooSmallRadiiAreScaledUpToReachTheTarget() throws IOException {
        String out = operators("M 0 0 A 1 1 0 0 1 20 0");

        assertThat(count(out, "c")).isGreaterThanOrEqualTo(1);
        assertThat(out).contains("20 0 c");
    }

    @Test
    void numbersWithExponentsAndSignsAreRead() throws IOException {
        String out = operators("M-1.5e0-2 L.5 1E1");

        assertThat(out).contains("-1.5 -2 m").contains("0.5 10 l");
    }

    @Test
    void emptyDataDrawsNothing() throws IOException {
        assertThat(count(operators(""), "m")).isZero();
    }

    @Test
    void aCommandWithMissingNumbersIsMalformed() {
        assertThatThrownBy(() -> operators("M 1")).isInstanceOf(IOException.class).hasMessageContaining("Malformed");
        assertThatThrownBy(() -> operators("M 0 0 L 5 5 C 1 2 3")).isInstanceOf(IOException.class);
    }

    @Test
    void aCommandFollowedByAnotherCommandIsMalformed() {
        assertThatThrownBy(() -> operators("M 0 0 L H 5")).isInstanceOf(IOException.class);
    }

    @Test
    void numbersBeforeAnyCommandAreUnsupported() {
        assertThatThrownBy(() -> operators("5 5 L 1 1")).isInstanceOf(IOException.class)
                .hasMessageContaining("Unsupported");
    }
}
