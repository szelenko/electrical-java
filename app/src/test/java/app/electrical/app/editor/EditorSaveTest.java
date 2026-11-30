package app.electrical.app.editor;

import static app.electrical.app.testing.Fx.await;
import static app.electrical.app.testing.Fx.onFx;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.Background;
import app.electrical.app.i18n.Messages;
import app.electrical.app.panels.PanelsModel;
import app.electrical.app.testing.Sample;
import app.electrical.core.editor.EditorSession;
import app.electrical.core.editor.ItemRef;
import app.electrical.core.geometry.SchematicPalette;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import app.electrical.core.storage.PanelStore;
import app.electrical.core.storage.PanelStoreException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/**
 * The save of the editor model against a real store: refused while the content has violations (the file stays as it
 * was, the first offending item is selected), allowed with a short-circuit warning, and a store failure is reported.
 */
@ExtendWith(ApplicationExtension.class)
class EditorSaveTest {

    @TempDir
    Path dir;

    private final Messages messages = new Messages();
    private final Background background = new Background();
    private PanelStore store;
    private PanelsModel panels;
    private StoredPanel stored;

    @Start
    void start(Stage stage) {
        // the FX toolkit only
    }

    @BeforeEach
    void open() throws PanelStoreException {
        store = PanelStore.open(dir);
        panels = new PanelsModel(store, background);
        stored = store.create("P");
    }

    @AfterEach
    void close() {
        background.shutdown();
        store.close();
    }

    private EditorModel model(FxRobot robot, StoredPanel panel, PanelContent content) {
        EditorModel[] model = new EditorModel[1];
        onFx(robot, () -> {
            EditorModel.Analysis analysis = EditorModel.Analysis.of(content);
            model[0] = new EditorModel(messages, background, panel, new EditorSession(content, false), analysis,
                    EditorModel.snapshotOf(messages.texts(), content, analysis.shortCircuitWires(),
                            SchematicPalette.LIGHT));
        });
        return model[0];
    }

    /** The outcome of one save call. */
    private static final class Outcome {
        final AtomicBoolean failed = new AtomicBoolean();
        final AtomicReference<StoredPanel> saved = new AtomicReference<>();

        boolean done() {
            return failed.get() || saved.get() != null;
        }
    }

    private Outcome save(FxRobot robot, EditorModel model) throws Exception {
        Outcome outcome = new Outcome();
        onFx(robot, () -> model.save(panels, outcome.saved::set, () -> outcome.failed.set(true)));
        await(outcome::done);
        await(() -> !model.savingProperty().get());
        return outcome;
    }

    private byte[] fileBytes() throws IOException {
        return Files.readAllBytes(dir.resolve(stored.id() + ".json"));
    }

    private static Wire wireToMissingElement(String id, String cableWire) {
        return new Wire(id, WireColour.BROWN, CrossSection.MM2_2_5, new Endpoint.CableWireRef(cableWire),
                new Endpoint.PoleTerminal("00000000-0000-4000-8000-00000000dead", 0, PoleSide.INPUT), List.of());
    }

    private static PanelContent withWires(PanelContent c, List<Wire> wires) {
        return new PanelContent(c.railWidthModules(), c.inputCableSide(), c.outputCableSide(), c.inputCables(),
                c.outputCables(), c.terminalRow(), c.bottomTerminalRow(), c.rails(), wires);
    }

    @Test
    void aPanelWithoutAnInputCableIsRefusedAndTheFileStaysAsItWas(FxRobot robot) throws Exception {
        PanelContent base = Sample.content();
        PanelContent invalid = new PanelContent(base.railWidthModules(), base.inputCableSide(),
                base.outputCableSide(), List.of(), base.outputCables(), base.terminalRow(), base.bottomTerminalRow(),
                base.rails(), List.of());
        EditorModel model = model(robot, stored, invalid);
        byte[] before = fileBytes();

        Outcome outcome = save(robot, model);

        assertThat(outcome.failed).isTrue();
        assertThat(outcome.saved.get()).isNull();
        assertThat(model.noticeProperty().get().text()).isEqualTo(messages.get("editor.saveRefused"));
        assertThat(model.noticeProperty().get().error()).isTrue();
        assertThat(fileBytes()).isEqualTo(before);
        assertThat(model.analysisProperty().get().violations()).isNotEmpty();
    }

    @Test
    void aRefusedSaveSelectsTheFirstViolatingItem(FxRobot robot) throws Exception {
        PanelContent base = Sample.content();
        String cableWire = base.inputCables().get(0).wires().get(0).id();
        Wire first = wireToMissingElement("00000000-0000-4000-8000-000000000a01", cableWire);
        Wire second = wireToMissingElement("00000000-0000-4000-8000-000000000a02", cableWire);
        EditorModel model = model(robot, stored, withWires(base, List.of(first, second)));
        byte[] before = fileBytes();

        Outcome outcome = save(robot, model);

        assertThat(outcome.failed).isTrue();
        assertThat(model.selectionProperty().get()).isEqualTo(new ItemRef(ItemRef.Kind.WIRE, first.id()));
        assertThat(model.noticeProperty().get().text()).isEqualTo(messages.get("editor.saveRefused"));
        assertThat(fileBytes()).isEqualTo(before);
        assertThat(model.savingProperty().get()).as("a refusal releases the save lock").isFalse();
    }

    @Test
    void aValidPanelIsSavedRightAfterARefusedOne(FxRobot robot) throws Exception {
        PanelContent base = Sample.content();
        String cableWire = base.inputCables().get(0).wires().get(0).id();
        Wire bad = wireToMissingElement("00000000-0000-4000-8000-000000000a01", cableWire);
        EditorModel model = model(robot, stored, withWires(base, List.of(bad)));
        assertThat(save(robot, model).failed).isTrue();

        // a refusal leaves the store untouched, so a valid panel saves normally afterwards
        EditorModel fixed = model(robot, stored, base);
        Outcome outcome = save(robot, fixed);

        assertThat(outcome.saved.get()).isNotNull();
        assertThat(outcome.failed).isFalse();
        assertThat(fixed.noticeProperty().get().text()).isEqualTo(messages.get("panels.view.saved"));
    }

    @Test
    void aPanelWithAShortCircuitIsSavedWithAWarning(FxRobot robot) throws Exception {
        EditorModel model = model(robot, stored, Sample.shortCircuit());

        Outcome outcome = save(robot, model);

        assertThat(outcome.failed).isFalse();
        assertThat(outcome.saved.get()).isNotNull();
        assertThat(model.noticeProperty().get().text()).isEqualTo(messages.get("panels.view.savedWithShortCircuits", "n", 1));
        assertThat(model.noticeProperty().get().error()).isTrue();
        assertThat(store.load(stored.id()).panel().content().wires()).hasSize(2);
        assertThat(model.dirtyProperty().get()).isFalse();
    }

    @Test
    void aCleanPanelIsSavedWithThePlainMessage(FxRobot robot) throws Exception {
        EditorModel model = model(robot, stored, Sample.content());

        Outcome outcome = save(robot, model);

        assertThat(outcome.saved.get()).isNotNull();
        assertThat(model.noticeProperty().get().text()).isEqualTo(messages.get("panels.view.saved"));
        assertThat(model.noticeProperty().get().error()).isFalse();
        assertThat(store.load(stored.id()).panel().content()).isEqualTo(Sample.content());
    }

    @Test
    void aStoreFailureIsReportedAndLeavesTheModelUsable(FxRobot robot) throws Exception {
        // the panel does not exist in the store: the write fails after the content passed the validation
        EditorModel model = model(robot, Sample.stored("Other", Sample.content()), Sample.content());

        Outcome outcome = save(robot, model);

        assertThat(outcome.failed).isTrue();
        assertThat(outcome.saved.get()).isNull();
        assertThat(model.noticeProperty().get().error()).isTrue();
        assertThat(model.noticeProperty().get().text()).isNotEqualTo(messages.get("panels.view.saved"));
        assertThat(model.savingProperty().get()).isFalse();
    }
}
