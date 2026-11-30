package app.electrical.core.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import app.electrical.core.geometry.Terminals;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Sheet size, margins, print scale and paper suggestion; ported from the web {@code pdfExport.spec.ts} and the backend {@code PageGeometryTest}. */
class PageGeometryTest {

    @Test
    void theMarginsAreTenTenAndEighteenMillimetres() {
        assertThat(PageGeometry.MARGIN_SIDE_MM).isEqualTo(10);
        assertThat(PageGeometry.MARGIN_TOP_MM).isEqualTo(10);
        assertThat(PageGeometry.MARGIN_BOTTOM_MM).isEqualTo(18);
    }

    @ParameterizedTest
    @CsvSource({
            "A4,PORTRAIT,210,297", "A4,LANDSCAPE,297,210", "A3,PORTRAIT,297,420", "A3,LANDSCAPE,420,297"})
    void thePageSizeFollowsPaperAndOrientation(Paper paper, Orientation orientation, double w, double h) {
        PageGeometry page = PageGeometry.of(paper, orientation);

        assertThat(page.widthMm()).isEqualTo(w);
        assertThat(page.heightMm()).isEqualTo(h);
        assertThat(page.printableWidthMm()).isEqualTo(w - 20);
        assertThat(page.printableHeightMm()).isEqualTo(h - 28);
    }

    @ParameterizedTest
    @CsvSource({"A4,PORTRAIT", "A4,LANDSCAPE", "A3,PORTRAIT", "A3,LANDSCAPE"})
    void aDrawingOfThePrintableSizePrintsAtOneToOne(Paper paper, Orientation orientation) {
        PageGeometry page = PageGeometry.of(paper, orientation);
        PageGeometry.Size fit = new PageGeometry.Size(page.printableWidthMm(), page.printableHeightMm());
        PageGeometry.Size twice = new PageGeometry.Size(fit.w() * 2, fit.h() * 2);

        assertThat(page.scale(fit)).isCloseTo(1, within(1e-10));
        assertThat(page.scale(twice)).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void theScaleIsLimitedByTheTighterOfWidthAndHeight() {
        PageGeometry a4 = PageGeometry.of(Paper.A4, Orientation.LANDSCAPE);

        assertThat(a4.scale(new PageGeometry.Size(554, 100))).isCloseTo(0.5, within(1e-10));
        assertThat(a4.scale(new PageGeometry.Size(100, 364))).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void aSmallDrawingIsEnlarged() {
        assertThat(PageGeometry.of(Paper.A4, Orientation.LANDSCAPE).scale(new PageGeometry.Size(138.5, 91)))
                .isCloseTo(2, within(1e-10));
    }

    @Test
    void aDrawingAtExactlyOneToFourStaysOnA4AndJustBelowItMovesToA3() {
        assertThat(PageGeometry.suggest(new PageGeometry.Size(1108, 100)))
                .isEqualTo(new PageGeometry.Suggestion(Paper.A4, Orientation.LANDSCAPE));
        assertThat(PageGeometry.suggest(new PageGeometry.Size(1108.5, 100)))
                .isEqualTo(new PageGeometry.Suggestion(Paper.A3, Orientation.LANDSCAPE));
    }

    @Test
    void theHeightCanBeTheLimitInLandscape() {
        assertThat(PageGeometry.suggest(new PageGeometry.Size(800, 728)).paper()).isEqualTo(Paper.A4);
        assertThat(PageGeometry.suggest(new PageGeometry.Size(800, 729)).paper()).isEqualTo(Paper.A3);
    }

    @Test
    void aTallDrawingIsPortraitAndJudgedAgainstThePortraitArea() {
        assertThat(PageGeometry.suggest(new PageGeometry.Size(100, 1076)))
                .isEqualTo(new PageGeometry.Suggestion(Paper.A4, Orientation.PORTRAIT));
        assertThat(PageGeometry.suggest(new PageGeometry.Size(100, 1077)))
                .isEqualTo(new PageGeometry.Suggestion(Paper.A3, Orientation.PORTRAIT));
        assertThat(PageGeometry.suggest(new PageGeometry.Size(761, 760)))
                .isEqualTo(new PageGeometry.Suggestion(Paper.A3, Orientation.LANDSCAPE));
    }

    @Test
    void aSquareDrawingIsLandscapeAndASmallOneKeepsA4() {
        assertThat(PageGeometry.suggest(new PageGeometry.Size(100, 100)).orientation()).isEqualTo(Orientation.LANDSCAPE);
        assertThat(PageGeometry.suggest(new PageGeometry.Size(300, 200)))
                .isEqualTo(new PageGeometry.Suggestion(Paper.A4, Orientation.LANDSCAPE));
    }

    @Test
    void theSuggestedA3PrintsAtLeastAtTheMinimumA4Scale() {
        PageGeometry.Size drawing = new PageGeometry.Size(1200, 500);

        assertThat(PageGeometry.suggest(drawing).paper()).isEqualTo(Paper.A3);
        assertThat(PageGeometry.of(Paper.A3, Orientation.LANDSCAPE).scale(drawing))
                .isGreaterThanOrEqualTo(PageGeometry.MIN_A4_SCALE);
    }

    @ParameterizedTest
    @CsvSource({"1,1:1", "0.5,1:2", "0.25,1:4", "0.2,1:5", "0.3,1:3", "0.37,1:3", "2,2:1", "1.25,1.3:1", "1.04,1:1"})
    void theScaleIsFormattedLikeTheWebDialog(double scale, String text) {
        assertThat(PageGeometry.formatScale(scale)).isEqualTo(text);
    }

    @Test
    void theDrawingSizeIncludesTheBoundsAndTheFiveMillimetrePaddingOnEachSide() {
        // the print fixture: bounds -400..7400 x -300..9000 u -> 780 x 930 mm + 10
        PageGeometry.Size size = PageGeometry.drawingSize(new Terminals.Bounds(-400, -300, 7800, 9300));

        assertThat(size.w()).isEqualTo(790);
        assertThat(size.h()).isEqualTo(940);
    }

    @Test
    void aTypicalPanelOnA4LandscapeFitsHeightFirst() {
        PageGeometry.Size size = PageGeometry.drawingSize(new Terminals.Bounds(0, 0, 7400, 6800));

        PageGeometry a4 = PageGeometry.of(Paper.A4, Orientation.LANDSCAPE);
        assertThat(a4.scale(size)).isCloseTo(182.0 / 690, within(1e-12));
        assertThat(PageGeometry.formatScale(a4.scale(size))).isEqualTo("1:4");
    }
}
