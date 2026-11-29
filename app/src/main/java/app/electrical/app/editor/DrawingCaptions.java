package app.electrical.app.editor;

import app.electrical.core.geometry.Captions;
import app.electrical.core.summary.Translate;

/**
 * The localised texts of the schematic drawing (cable captions, row titles, ATS names); shared by the screen and the
 * PDF. Everything is resolved when the captions are built, so the result can be used on any thread.
 */
public final class DrawingCaptions {

    /** Stands for the cable number while the caption pattern is looked up. */
    private static final String NUMBER = "\u0000";

    private DrawingCaptions() {
    }

    public static Captions of(Translate t) {
        String input = t.get("editor.canvas.inputCaption", "n", NUMBER);
        String output = t.get("editor.canvas.outputCaption", "n", NUMBER);
        return new Captions(n -> input.replace(NUMBER, String.valueOf(n)),
                n -> output.replace(NUMBER, String.valueOf(n)), t.get("domain.rowTitle.top"),
                t.get("domain.rowTitle.bottom"), t.get("domain.ats.name"),
                t.get("domain.ats.sourceA"), t.get("domain.ats.sourceB"));
    }
}
