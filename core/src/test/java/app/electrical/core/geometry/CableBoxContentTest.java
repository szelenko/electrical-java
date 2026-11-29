package app.electrical.core.geometry;

import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.CableSide;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Icon, caption and label anchors of a cable box and the text fitting. */
class CableBoxContentTest {

    private static CableBox box(CableSide side, int x, int y, int w, int h) {
        return new CableBox("c", CableKind.INPUT, side, 0, 0, CableIcon.FLASH, "", x, y, w, h, List.of());
    }

    @Test
    void aTopBoxMeasuresDepthsFromItsTopEdge() {
        var content = CableBoxContent.of(box(CableSide.TOP, 50, 50, 150, 250));

        assertThat(content.icon()).isEqualTo(new Pt(125, 50 + 20 + 25));
        assertThat(content.caption()).isEqualTo(new Pt(125, 50 + 120));
        assertThat(content.label()).isEqualTo(new Pt(125, 50 + 170));
        assertThat(content.rotated()).isFalse();
        assertThat(content.room()).isEqualTo(150 - 30);
    }

    @Test
    void aBottomBoxMeasuresDepthsFromItsBottomEdge() {
        var content = CableBoxContent.of(box(CableSide.BOTTOM, 200, 6350, 100, 250));

        assertThat(content.icon()).isEqualTo(new Pt(250, 6600 - 45));
        assertThat(content.caption()).isEqualTo(new Pt(250, 6600 - 120));
        assertThat(content.label()).isEqualTo(new Pt(250, 6600 - 170));
    }

    @Test
    void sideBoxesAreRotatedAndMeasureFromTheOuterEdge() {
        var left = CableBoxContent.of(box(CableSide.LEFT, 50, 50, 250, 250));
        var right = CableBoxContent.of(box(CableSide.RIGHT, 11100, 50, 250, 150));

        assertThat(left.rotated()).isTrue();
        assertThat(left.caption()).isEqualTo(new Pt(50 + 120, 175));
        assertThat(right.caption()).isEqualTo(new Pt(11350 - 120, 125));
        assertThat(right.room()).isEqualTo(150 - 30);
    }

    @Test
    void aShortTextKeepsTheNormalSize() {
        assertThat(CableBoxContent.fit("In 1", 120)).isEqualTo(new CableBoxContent.Fitted("In 1", 35, false));
    }

    @Test
    void aLongerTextIsScaledDownButNotBelow18() {
        // 6 glyphs at 35 = 126 > 120; floor(120 / 3.6) = 33 and 6 x 33 x 0.6 = 118.8 fits
        assertThat(CableBoxContent.fit("123456", 120)).isEqualTo(new CableBoxContent.Fitted("123456", 33, false));
    }

    @Test
    void aTextThatStillDoesNotFitIsTruncatedWithAnEllipsis() {
        // 16 glyphs: size 12 -> 18; keep floor(120 / 10.8) - 1 = 10 glyphs
        var fitted = CableBoxContent.fit("0123456789ABCDEF", 120);

        assertThat(fitted).isEqualTo(new CableBoxContent.Fitted("0123456789…", 18, true));
    }

    @Test
    void truncationCountsCodePointsNotUtf16Units() {
        String text = "😀".repeat(16);

        var fitted = CableBoxContent.fit(text, 120);

        assertThat(fitted.text().codePointCount(0, fitted.text().length())).isEqualTo(11);
        assertThat(fitted.truncated()).isTrue();
    }

    @Test
    void aVeryNarrowRoomKeepsOnlyTheEllipsis() {
        assertThat(CableBoxContent.fit("abc", 5)).isEqualTo(new CableBoxContent.Fitted("…", 18, true));
        assertThat(Optional.of(CableBoxContent.TEXT_MIN_SIZE)).contains(18);
    }
}
