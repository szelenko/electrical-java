package app.electrical.app.settings;

import static org.assertj.core.api.Assertions.assertThat;

import javafx.geometry.Rectangle2D;
import org.junit.jupiter.api.Test;

/** The remembered dialog size: validity and the clamping to the visual bounds of a screen. */
class WindowSizeTest {

    private static final Rectangle2D SCREEN = new Rectangle2D(0, 0, 1920, 1040);

    // ---- isSet / normalisation ----

    @Test
    void aPositiveSizeIsSet() {
        assertThat(new WindowSize(800, 600).isSet()).isTrue();
    }

    @Test
    void unsetIsNotSet() {
        assertThat(WindowSize.UNSET.isSet()).isFalse();
    }

    @Test
    void aNonPositiveSideNormalisesBothSidesToUnset() {
        assertThat(new WindowSize(0, 500)).isEqualTo(WindowSize.UNSET);
        assertThat(new WindowSize(500, 0)).isEqualTo(WindowSize.UNSET);
        assertThat(new WindowSize(-1, -1)).isEqualTo(WindowSize.UNSET);
        assertThat(new WindowSize(-1, -1).isSet()).isFalse();
    }

    // ---- clampedTo ----

    @Test
    void aSizeInsideTheScreenIsKept() {
        assertThat(new WindowSize(800, 600).clampedTo(SCREEN, 420, 320)).isEqualTo(new WindowSize(800, 600));
    }

    @Test
    void aSizeLargerThanTheScreenIsCappedAtTheBounds() {
        assertThat(new WindowSize(5000, 4000).clampedTo(SCREEN, 420, 320)).isEqualTo(new WindowSize(1920, 1040));
    }

    @Test
    void eachSideIsClampedIndependently() {
        assertThat(new WindowSize(5000, 500).clampedTo(SCREEN, 420, 320)).isEqualTo(new WindowSize(1920, 500));
        assertThat(new WindowSize(600, 4000).clampedTo(SCREEN, 420, 320)).isEqualTo(new WindowSize(600, 1040));
    }

    @Test
    void aSizeBelowTheMinimumIsRaisedToTheMinimum() {
        assertThat(new WindowSize(100, 90).clampedTo(SCREEN, 420, 320)).isEqualTo(new WindowSize(420, 320));
    }

    @Test
    void anUnsetSizeStaysUnset() {
        assertThat(WindowSize.UNSET.clampedTo(SCREEN, 420, 320)).isEqualTo(WindowSize.UNSET);
    }

    @Test
    void onATinyScreenTheResultNeverExceedsTheBoundsWhenTheMinimumIsCappedToo() {
        // the dialog passes min(minimum, bounds) as the minimum; the clamp must then fit the screen
        Rectangle2D tiny = new Rectangle2D(0, 0, 300, 250);
        int minWidth = (int) Math.min(420, tiny.getWidth());
        int minHeight = (int) Math.min(320, tiny.getHeight());

        WindowSize clamped = new WindowSize(2000, 2000).clampedTo(tiny, minWidth, minHeight);

        assertThat(clamped).isEqualTo(new WindowSize(300, 250));
    }

    @Test
    void aMinimumLargerThanTheBoundsWinsOverTheBounds() {
        // documents the contract of the method itself: the caller is responsible for capping the minimum
        Rectangle2D tiny = new Rectangle2D(0, 0, 300, 250);

        assertThat(new WindowSize(2000, 2000).clampedTo(tiny, 420, 320)).isEqualTo(new WindowSize(420, 320));
    }
}
