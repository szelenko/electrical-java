package app.electrical.app.editor;

import app.electrical.app.i18n.Messages;
import app.electrical.app.panels.PanelsModel;
import app.electrical.app.panels.Screen;
import app.electrical.app.panels.StoreErrors;
import app.electrical.core.geometry.Captions;
import app.electrical.core.geometry.Drawing;
import app.electrical.core.geometry.SchematicArt;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.shortcircuit.ShortCircuit;
import app.electrical.core.shortcircuit.ShortCircuitChecker;
import app.electrical.core.validation.PanelValidator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignA;

/**
 * The panel screen of the current slice: the panel name, the summary counts and the read-only schematic
 * (editing comes in later slices). The panel is loaded and its counts and drawing computed off the FX thread.
 */
public final class EditorScreen implements Screen {

    /** Counts shown by the placeholder. */
    record Counts(int inputCables, int outputCables, int rails, int devices, int terminalBlocks, int wires,
                  int shortCircuits, int violations) {

        static Counts of(StoredPanel stored, List<ShortCircuit> shortCircuits) {
            var content = stored.panel().content();
            int elements = content.rails().stream().mapToInt(r -> r.elements().size()).sum();
            int blocks = content.rails().stream().mapToInt(r -> r.terminalBlocks().size()).sum()
                    + content.terminalRow().size() + content.bottomTerminalRow().size();
            return new Counts(content.inputCables().size(), content.outputCables().size(), content.rails().size(),
                    elements, blocks, content.wires().size(), shortCircuits.size(),
                    PanelValidator.validate(stored.panel()).size());
        }
    }

    private record Loaded(StoredPanel panel, Counts counts, Drawing drawing, Map<String, String> tooltips) {
    }

    private final Messages messages;
    private final VBox root = new VBox(12);

    public EditorScreen(Messages messages, PanelsModel model, String panelId, Runnable back) {
        this.messages = messages;
        root.setPadding(new Insets(16));
        root.setId("editorScreen");
        Button backButton = new Button(messages.get("editor.backToList"), new FontIcon(MaterialDesignA.ARROW_LEFT));
        backButton.setId("backButton");
        backButton.setOnAction(e -> back.run());
        root.getChildren().addAll(backButton, new Label(messages.get("common.loading")));
        model.load(panelId, stored -> compute(messages, stored), loaded -> render(backButton, loaded), failure -> {
            Label error = new Label(StoreErrors.describe(messages, failure));
            error.getStyleClass().add("error-text");
            error.setId("errorMessage");
            root.getChildren().setAll(backButton, error);
        });
    }

    /** Runs off the FX thread: the short-circuit check, the counts, the drawing and its tooltips. */
    private static Loaded compute(Messages messages, StoredPanel stored) {
        PanelContent content = stored.panel().content();
        List<ShortCircuit> shortCircuits = ShortCircuitChecker.check(content);
        Set<String> wireIds = shortCircuits.stream().flatMap(group -> group.wireIds().stream())
                .collect(Collectors.toSet());
        return new Loaded(stored, Counts.of(stored, shortCircuits), drawing(messages, content, wireIds),
                CableTooltips.of(messages, content));
    }

    private static Drawing drawing(Messages messages, PanelContent content, Set<String> shortCircuitWireIds) {
        Captions captions = new Captions(n -> messages.get("editor.canvas.inputCaption", "n", n),
                n -> messages.get("editor.canvas.outputCaption", "n", n), messages.get("domain.rowTitle.top"),
                messages.get("domain.rowTitle.bottom"), messages.get("domain.ats.name"),
                messages.get("domain.ats.sourceA"), messages.get("domain.ats.sourceB"));
        return SchematicArt.of(content, captions, shortCircuitWireIds);
    }

    private void render(Button backButton, Loaded loaded) {
        Counts c = loaded.counts();
        Label name = new Label(loaded.panel().name());
        name.getStyleClass().add("title-2");
        name.setId("editorPanelName");
        VBox summary = new VBox(4,
                line("panels.summary.inputCables", c.inputCables()),
                line("panels.summary.outputCables", c.outputCables()),
                line("panels.summary.rails", c.rails()),
                line("panels.summary.devices", c.devices()),
                line("panels.summary.terminalBlocks", c.terminalBlocks()),
                line("panels.summary.wires", c.wires()),
                new Label(c.shortCircuits() == 0 ? messages.get("panels.summary.noShortCircuits")
                        : messages.get("panels.summary.foundShortCircuits", "n", c.shortCircuits())),
                new Label(messages.get("panels.view.shortCircuitScope")));
        summary.setId("editorSummary");
        if (c.violations() > 0) {
            Label violations = new Label(messages.get("editor.violations", "n", c.violations()));
            violations.getStyleClass().add("error-text");
            summary.getChildren().add(violations);
        }
        SchematicView view = new SchematicView();
        view.setId("schematicView");
        view.setDrawing(loaded.drawing(), loaded.tooltips());
        summary.setMinWidth(220);
        summary.setPadding(new Insets(0, 12, 0, 0));
        BorderPane body = new BorderPane();
        body.setLeft(summary);
        body.setCenter(view);
        VBox.setVgrow(body, Priority.ALWAYS);
        root.getChildren().setAll(new HBox(12, backButton, name), body);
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
