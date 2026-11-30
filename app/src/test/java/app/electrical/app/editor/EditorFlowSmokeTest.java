package app.electrical.app.editor;

import static app.electrical.app.testing.Fx.await;
import static app.electrical.app.testing.Fx.onFx;
import static app.electrical.app.testing.Fx.present;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.ElectricalApp;
import app.electrical.app.export.PdfExporter;
import app.electrical.app.i18n.Messages;
import app.electrical.app.testing.Fx;
import app.electrical.app.testing.Menus;
import app.electrical.core.format.PanelCodec;
import app.electrical.core.geometry.Pt;
import app.electrical.core.geometry.Terminals;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.pdf.Orientation;
import app.electrical.core.pdf.Paper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.stream.Stream;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.stage.Stage;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

/**
 * Headless end-to-end flow in the whole application (isolated data directory): create a panel, open the editor,
 * add a rail and a device, draw a wire, undo / redo, save, make a short circuit, save and export a PDF of the saved
 * panel. The native file chooser of the export dialog cannot be driven headlessly, so the PDF is written by the same
 * exporter the dialog calls.
 */
@ExtendWith(ApplicationExtension.class)
class EditorFlowSmokeTest {

    @TempDir
    Path data;

    private String previousData;
    private final Messages messages = new Messages();

    @Start
    void start(Stage stage) throws IOException {
        previousData = System.getProperty("electrical.data.dir");
        Path base = Path.of(previousData);
        Files.createDirectories(base);
        // under build/ (the temp folder of the test is created before @Start, so it is used directly)
        System.setProperty("electrical.data.dir", Files.createTempDirectory(base, "flow").toString());
        new ElectricalApp().start(stage);
    }

    @AfterEach
    void restore() {
        Fx.restoreProperty("electrical.data.dir", previousData);
    }

    private SchematicView view(FxRobot robot) {
        return robot.lookup("#schematicView").queryAs(SchematicView.class);
    }

    private Point2D screenOf(FxRobot robot, Endpoint endpoint) {
        SchematicView view = view(robot);
        Pt pt = Terminals.endpointPoint(view.committed().drawing().layout(), endpoint).orElseThrow();
        Node background = view.lookupAll("*").stream().filter(n -> n.getUserData() instanceof Target.Background)
                .findFirst().orElseThrow();
        return background.localToScreen(pt.x(), pt.y());
    }

    private void draw(FxRobot robot, Endpoint from, Endpoint to) throws Exception {
        int before = view(robot).committed().content().wires().size();
        robot.clickOn(screenOf(robot, from), MouseButton.PRIMARY);
        WaitForAsyncUtils.waitForFxEvents();
        robot.clickOn(screenOf(robot, to), MouseButton.PRIMARY);
        await(() -> view(robot).committed().content().wires().size() == before + 1);
    }

    private Path panelFile() throws IOException {
        Path dir = Path.of(System.getProperty("electrical.data.dir"));
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(f -> f.getFileName().toString().endsWith(".json")).findFirst().orElse(null);
        }
    }

    private StoredPanel savedPanel() {
        try {
            Path file = panelFile();
            return file == null ? null : PanelCodec.read(Files.readString(file));
        } catch (Exception e) {
            // a file that is being replaced or half read: not saved yet
            return null;
        }
    }

    private void createPanel(FxRobot robot, String name) throws Exception {
        await(() -> present(robot, "#menuBar") && !Menus.disabled(robot, "menuFileNew"));
        Menus.fire(robot, "menuFileNew");
        await(() -> present(robot, "#nameField"));
        onFx(robot, () -> robot.lookup("#nameField").queryAs(TextField.class).setText(name));
        robot.clickOn("#nameSubmit");
        await(() -> present(robot, "#schematicView"));
    }

    private void save(FxRobot robot, int expectedWires) throws Exception {
        await(() -> !Menus.disabled(robot, "menuFileSave"));
        robot.press(KeyCode.CONTROL).press(KeyCode.S).release(KeyCode.S).release(KeyCode.CONTROL);
        await(() -> {
            StoredPanel saved = savedPanel();
            return saved != null && saved.panel().content().wires().size() == expectedWires;
        });
        await(() -> Menus.disabled(robot, "menuFileSave"));
    }

    @Test
    void createDrawSaveShortCircuitAndExportFlow(FxRobot robot) throws Exception {
        createPanel(robot, "Щит потік");
        assertThat(robot.lookup("#editorPanelName").queryLabeled().getText()).isEqualTo("Щит потік");
        assertThat(robot.lookup("#undoButton").queryAs(Button.class).isDisabled()).as("nothing to undo yet").isTrue();

        // rail
        robot.clickOn("#addRailButton");
        await(() -> view(robot).committed().content().rails().size() == 1);

        // a device from the add-element dialog
        robot.clickOn("#addElementButton");
        await(() -> present(robot, "#add-breaker"));
        robot.clickOn("#add-breaker");
        await(() -> !present(robot, "#add-breaker"));
        await(() -> view(robot).committed().content().rails().get(0).elements().size() == 1);
        String device = view(robot).committed().content().rails().get(0).elements().get(0).id();
        List<CableWire> cableWires = view(robot).committed().content().inputCables().get(0).wires();
        Endpoint input = new Endpoint.PoleTerminal(device, 0, PoleSide.INPUT);

        // a wire from the first cable wire to the device input, undo and redo
        draw(robot, new Endpoint.CableWireRef(cableWires.get(0).id()), input);
        assertThat(view(robot).committed().shortCircuitWires()).as("one source: no short circuit").isEmpty();
        robot.clickOn("#undoButton");
        await(() -> view(robot).committed().content().wires().isEmpty());
        robot.clickOn("#redoButton");
        await(() -> view(robot).committed().content().wires().size() == 1);

        // save: the file holds the rail, the device and the wire
        save(robot, 1);
        StoredPanel saved = savedPanel();
        assertThat(saved.name()).isEqualTo("Щит потік");
        assertThat(saved.panel().content().rails()).hasSize(1);
        assertThat(saved.panel().content().rails().get(0).elements()).hasSize(1);
        assertThat(saved.panel().content().wires()).hasSize(1);

        // the second source on the same device input: a short circuit, highlighted and listed
        draw(robot, new Endpoint.CableWireRef(cableWires.get(1).id()), input);
        await(() -> view(robot).committed().shortCircuitWires().size() == 2);
        await(() -> robot.lookup("#shortCircuits").queryAs(Node.class)
                .lookupAll(".label").stream().anyMatch(n -> n instanceof Label l
                        && messages.get("panels.view.shortCircuitsHeading", "n", 1).equals(l.getText())));
        assertThat(robot.lookup("#shortCircuits").queryAs(Node.class).lookupAll(".label").stream()
                .map(n -> ((Label) n).getText())).doesNotContain(messages.get("panels.view.noShortCircuits"));

        // saving a panel with a short circuit is allowed
        save(robot, 2);
        StoredPanel shorted = savedPanel();
        assertThat(shorted.panel().content().wires()).hasSize(2);

        // the export dialog opens for the saved panel; the file itself is written by the exporter it uses
        robot.clickOn("#exportPdfButton");
        await(() -> present(robot, "#exportScale"));
        assertThat(robot.lookup("#exportPdfStart").queryAs(Button.class).isDisabled()).isFalse();
        onFx(robot, () -> robot.lookup(".button").queryAllAs(Button.class).stream()
                .filter(b -> messages.get("common.cancel").equals(b.getText())).findFirst().orElseThrow().fire());
        await(() -> !present(robot, "#exportScale"));

        Path pdf = data.resolve("export.pdf");
        PdfExporter.export(pdf, shorted, Paper.A4, Orientation.LANDSCAPE, messages.texts(), ZonedDateTime.now());
        assertThat(pdf).isRegularFile();
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            assertThat(document.getNumberOfPages()).isGreaterThanOrEqualTo(1);
            String text = new PDFTextStripper().getText(document);
            assertThat(text).contains("Щит потік").contains(messages.get("pdf.stamp.shortCircuits"));
        }
    }

    @Test
    void anEditedButUnsavedPanelEnablesSaveAndLeavesNothingOnDisk(FxRobot robot) throws Exception {
        createPanel(robot, "Нове");
        // creating writes the panel; the editor starts clean
        assertThat(Menus.disabled(robot, "menuFileSave")).isTrue();

        robot.clickOn("#addRailButton");
        await(() -> view(robot).committed().content().rails().size() == 1);

        assertThat(Menus.disabled(robot, "menuFileSave")).isFalse();
        assertThat(savedPanel().panel().content().rails()).as("the file still has the saved state").isEmpty();
    }
}
