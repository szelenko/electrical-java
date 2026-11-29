package app.electrical.app.panels;

import javafx.scene.Node;

/** A screen of the main window; {@link #dispose()} removes the listeners it registered on shared state. */
public interface Screen {

    Node node();

    void dispose();
}
