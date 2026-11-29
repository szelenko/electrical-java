package app.electrical.app.editor;

import app.electrical.core.editor.ItemRef;
import app.electrical.core.geometry.Pt;
import app.electrical.core.model.Endpoint;

/** What a pointer position hits on the canvas; carried by the invisible hit nodes as their user data. */
sealed interface Target {

    /** Hover text, empty for none. */
    String title();

    /** The sheet or the empty canvas. */
    record Background() implements Target {
        @Override
        public String title() {
            return "";
        }
    }

    /** A selectable item: rail, element, block, busbar, cable box or wire. */
    record Item(ItemRef ref, String title) implements Target {
    }

    /** The click zone that switches an element. */
    record Toggle(String elementId, double x, double y, double w, double h, String title) implements Target {
    }

    /** A contact a wire can start or end on. */
    record Terminal(Endpoint endpoint, Pt at, double radius, String title) implements Target {
    }

    /** The handle at the right end of the selected busbar. */
    record BusbarEdge(String busbarId, String title) implements Target {
    }

    /** A bend handle of the selected wire. */
    record Bend(String wireId, int index, String title) implements Target {
    }
}
