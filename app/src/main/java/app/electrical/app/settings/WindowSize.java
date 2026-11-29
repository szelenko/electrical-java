package app.electrical.app.settings;

import javafx.geometry.Rectangle2D;

/**
 * The remembered outer size of a dialog window in pixels. {@link #UNSET} (both 0) means "never resized": the dialog
 * opens at its default size.
 */
public record WindowSize(int width, int height) {

    public static final WindowSize UNSET = new WindowSize(0, 0);

    public WindowSize {
        if (width <= 0 || height <= 0) {
            width = 0;
            height = 0;
        }
    }

    public boolean isSet() {
        return width > 0;
    }

    /** This size limited to {@code bounds} (the visual bounds of a screen) but not below the minimum; an unset size stays unset. */
    public WindowSize clampedTo(Rectangle2D bounds, int minWidth, int minHeight) {
        if (!isSet()) {
            return this;
        }
        int w = (int) Math.max(minWidth, Math.min(width, bounds.getWidth()));
        int h = (int) Math.max(minHeight, Math.min(height, bounds.getHeight()));
        return new WindowSize(w, h);
    }
}
