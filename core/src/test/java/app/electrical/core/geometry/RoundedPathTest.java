package app.electrical.core.geometry;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Rounded wire corners; the first case is a wire of {@code shared/fixtures/print-schematic.svg}. */
class RoundedPathTest {

    private static PathCommand.ArcTo arc(double r, boolean sweep, double x, double y) {
        return new PathCommand.ArcTo(r, sweep, x, y);
    }

    @Test
    void cornersBecomeArcsOfRadius3mm() {
        // fixture: M100 300 L100 1070 A30 30 0 0 0 130 1100 L258 1100 A30 30 0 0 1 288 1130 L288 1900
        var path = PathCommand.rounded(List.of(new Pt(100, 300), new Pt(100, 1100), new Pt(288, 1100),
                new Pt(288, 1900)));

        assertThat(path).containsExactly(new PathCommand.MoveTo(100, 300), new PathCommand.LineTo(100, 1070),
                arc(30, false, 130, 1100), new PathCommand.LineTo(258, 1100), arc(30, true, 288, 1130),
                new PathCommand.LineTo(288, 1900));
    }

    @Test
    void theRadiusShrinksToHalfOfTheShorterSegment() {
        // fixture: M150 300 L150 375 A25 25 0 0 1 125 400 ... (a 50 u segment between two turns)
        var path = PathCommand.rounded(List.of(new Pt(150, 300), new Pt(150, 400), new Pt(100, 400),
                new Pt(100, 300)));

        assertThat(path).containsExactly(new PathCommand.MoveTo(150, 300), new PathCommand.LineTo(150, 375),
                arc(25, true, 125, 400), new PathCommand.LineTo(125, 400), arc(25, true, 100, 375),
                new PathCommand.LineTo(100, 300));
    }

    @Test
    void collinearPointsAndRepeatedPointsGetNoArc() {
        var path = PathCommand.rounded(List.of(new Pt(0, 0), new Pt(0, 0), new Pt(0, 100), new Pt(0, 300)));

        assertThat(path).containsExactly(new PathCommand.MoveTo(0, 0), new PathCommand.LineTo(0, 100),
                new PathCommand.LineTo(0, 300));
    }

    @Test
    void aTwoPointWireIsOneLine() {
        assertThat(PathCommand.rounded(List.of(new Pt(0, 0), new Pt(50, 0)))).containsExactly(
                new PathCommand.MoveTo(0, 0), new PathCommand.LineTo(50, 0));
        assertThat(PathCommand.rounded(List.of())).isEmpty();
    }

    @Test
    void aReversalGetsNoArc() {
        var path = PathCommand.rounded(List.of(new Pt(0, 0), new Pt(100, 0), new Pt(0, 0)));

        assertThat(path).containsExactly(new PathCommand.MoveTo(0, 0), new PathCommand.LineTo(100, 0),
                new PathCommand.LineTo(0, 0));
    }
}
