package app.electrical.app.editor;

import app.electrical.app.i18n.Messages;
import app.electrical.app.panels.PanelsModel;
import app.electrical.app.panels.Screen;
import app.electrical.app.panels.StoreErrors;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.shortcircuit.ShortCircuitChecker;
import app.electrical.core.validation.PanelValidator;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignA;

/**
 * Stand-in for the schematic editor (a later slice): the panel name and summary counts, nothing editable.
 * The panel is loaded and its counts computed off the FX thread.
 */
public final class EditorPlaceholderScreen implements Screen {

    /** Counts shown by the placeholder. */
    record Counts(int inputCables, int outputCables, int rails, int devices, int terminalBlocks, int wires,
                  int shortCircuits, int violations) {

        static Counts of(StoredPanel stored) {
            var content = stored.panel().content();
            int elements = content.rails().stream().mapToInt(r -> r.elements().size()).sum();
            int blocks = content.rails().stream().mapToInt(r -> r.terminalBlocks().size()).sum()
                    + content.terminalRow().size() + content.bottomTerminalRow().size();
            return new Counts(content.inputCables().size(), content.outputCables().size(), content.rails().size(),
                    elements, blocks, content.wires().size(), ShortCircuitChecker.check(content).size(),
                    PanelValidator.validate(stored.panel()).size());
        }
    }

    private record Loaded(StoredPanel panel, Counts counts) {
    }

    private final Messages messages;
    private final VBox root = new VBox(12);

    public EditorPlaceholderScreen(Messages messages, PanelsModel model, String panelId, Runnable back) {
        this.messages = messages;
        root.setPadding(new Insets(16));
        root.setId("editorScreen");
        Button backButton = new Button(messages.get("editor.backToList"), new FontIcon(MaterialDesignA.ARROW_LEFT));
        backButton.setId("backButton");
        backButton.setOnAction(e -> back.run());
        root.getChildren().addAll(backButton, new Label(messages.get("common.loading")));
        model.load(panelId, stored -> new Loaded(stored, Counts.of(stored)), loaded -> render(backButton, loaded),
                failure -> {
            Label error = new Label(StoreErrors.describe(messages, failure));
            error.getStyleClass().add("error-text");
            error.setId("errorMessage");
            root.getChildren().setAll(backButton, error);
        });
    }

    private void render(Button backButton, Loaded loaded) {
        Counts c = loaded.counts();
        Label name = new Label(loaded.panel().name());
        name.getStyleClass().add("title-2");
        name.setId("editorPanelName");
        VBox summary = new VBox(4,
                line("summary.inputCables", c.inputCables()),
                line("summary.outputCables", c.outputCables()),
                line("summary.rails", c.rails()),
                line("summary.devices", c.devices()),
                line("summary.terminalBlocks", c.terminalBlocks()),
                line("summary.wires", c.wires()),
                new Label(c.shortCircuits() == 0 ? messages.get("summary.noShortCircuits")
                        : messages.get("summary.foundShortCircuits", "n", c.shortCircuits())),
                new Label(messages.get("panels.view.shortCircuitScope")));
        summary.setId("editorSummary");
        if (c.violations() > 0) {
            Label violations = new Label(messages.get("editor.violations", "n", c.violations()));
            violations.getStyleClass().add("error-text");
            summary.getChildren().add(violations);
        }
        Label placeholder = new Label(messages.get("editor.placeholder"));
        placeholder.getStyleClass().add("muted");
        root.getChildren().setAll(backButton, name, summary, placeholder);
    }

    private Label line(String key, int count) {
        return new Label(messages.get(key) + ": " + count);
    }

    @Override
    public Node node() {
        return root;
    }

    @Override
    public void dispose() {
        // holds no listeners on shared state
    }
}
