package app.electrical.app.export;

import static app.electrical.app.testing.Fx.await;
import static app.electrical.app.testing.Fx.onFx;
import static app.electrical.app.testing.Fx.present;
import static app.electrical.app.testing.Fx.text;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.i18n.Messages;
import app.electrical.app.testing.Sample;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.StoredPanel;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.RadioButton;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/** The export dialog before the file chooser: paper and orientation, scale, suggestions, unsaved and invalid notes. */
@ExtendWith(ApplicationExtension.class)
class ExportDialogTest {

    private final Messages messages = new Messages();

    @Start
    void start(Stage stage) {
        // the FX toolkit only
    }

    private ExportDialog open(FxRobot robot, StoredPanel panel, ExportDialog.SaveFirst saveFirst) throws Exception {
        ExportDialog[] dialog = new ExportDialog[1];
        onFx(robot, () -> {
            dialog[0] = new ExportDialog(messages, null, panel, saveFirst, done -> { });
            dialog[0].show();
        });
        await(() -> present(robot, "#exportScale"));
        return dialog[0];
    }

    private static boolean shown(FxRobot robot, String id) {
        Node node = robot.lookup(id).query();
        return node.isVisible() && node.isManaged();
    }

    private static PanelContent tall() {
        PanelContent content = Sample.content();
        List<Rail> rails = new ArrayList<>(content.rails());
        for (int i = 0; i < 7; i++) {
            rails.add(new Rail(String.format("00000000-0000-4000-8000-%012d", 6000 + i), 2500, List.of(), List.of(),
                    List.of()));
        }
        return new PanelContent(content.railWidthModules(), content.inputCableSide(), content.outputCableSide(),
                content.inputCables(), content.outputCables(), content.terminalRow(), content.bottomTerminalRow(), rails,
                content.wires());
    }

    private static PanelContent withoutInputCables() {
        PanelContent content = Sample.content();
        return new PanelContent(content.railWidthModules(), content.inputCableSide(), content.outputCableSide(),
                List.of(), content.outputCables(), content.terminalRow(), content.bottomTerminalRow(), content.rails(),
                List.of());
    }

    @Test
    void aSmallWideSavedPanelPreselectsA4LandscapeAndEnablesTheExport(FxRobot robot) throws Exception {
        open(robot, Sample.stored("P", Sample.content()), null);

        assertThat(text(robot, "#exportScale")).contains("A4");
        assertThat(robot.lookup(".radio-button").queryAllAs(RadioButton.class).stream().filter(RadioButton::isSelected)
                .map(RadioButton::getText)).containsExactlyInAnyOrder("A4", messages.get("editor.export.landscape")); // the sample drawing is wider than tall
        assertThat(shown(robot, "#exportSuggestA3")).isFalse();
        assertThat(shown(robot, "#exportUnsaved")).isFalse();
        assertThat(shown(robot, "#exportInvalid")).isFalse();
        assertThat(robot.lookup("#exportPdfStart").queryAs(Button.class).isDisabled()).isFalse();
        assertThat(robot.lookup("#exportPdfStart").queryAs(Button.class).getText())
                .isEqualTo(messages.get("editor.export.export"));
    }

    @Test
    void aLargeDrawingPreselectsA3AndExplainsWhy(FxRobot robot) throws Exception {
        open(robot, Sample.stored("P", tall()), null);

        assertThat(shown(robot, "#exportSuggestA3")).isTrue();
        assertThat(text(robot, "#exportScale")).contains("A3");
    }

    @Test
    void choosingAnotherPaperChangesTheShownScale(FxRobot robot) throws Exception {
        open(robot, Sample.stored("P", Sample.content()), null);
        String before = text(robot, "#exportScale");

        onFx(robot, () -> robot.lookup(".radio-button").queryAllAs(RadioButton.class).stream()
                .filter(r -> "A3".equals(r.getText())).findFirst().orElseThrow().setSelected(true));

        assertThat(text(robot, "#exportScale")).contains("A3").isNotEqualTo(before);
    }

    @Test
    void choosingAnotherOrientationChangesTheShownScaleToo(FxRobot robot) throws Exception {
        open(robot, Sample.stored("P", Sample.content()), null);
        String before = text(robot, "#exportScale");

        onFx(robot, () -> robot.lookup(".radio-button").queryAllAs(RadioButton.class).stream()
                .filter(r -> messages.get("editor.export.portrait").equals(r.getText())).findFirst().orElseThrow()
                .setSelected(true));

        assertThat(text(robot, "#exportScale")).isNotEqualTo(before);
    }

    @Test
    void withUnsavedChangesTheDialogWarnsAndOffersSaveAndExport(FxRobot robot) throws Exception {
        open(robot, Sample.stored("P", Sample.content()), (onSaved, onFailed) -> { });

        assertThat(shown(robot, "#exportUnsaved")).isTrue();
        assertThat(robot.lookup("#exportPdfStart").queryAs(Button.class).getText())
                .isEqualTo(messages.get("editor.export.exportSaved"));
        assertThat(robot.lookup(".button").queryAllAs(Button.class).stream().map(Button::getText))
                .contains(messages.get("editor.export.saveAndExport"));
    }

    @Test
    void withoutUnsavedChangesThereIsNoSaveAndExportButton(FxRobot robot) throws Exception {
        open(robot, Sample.stored("P", Sample.content()), null);

        assertThat(robot.lookup(".button").queryAllAs(Button.class).stream().map(Button::getText))
                .doesNotContain(messages.get("editor.export.saveAndExport"));
    }

    @Test
    void aSavedPanelWithViolationsCannotBeExported(FxRobot robot) throws Exception {
        open(robot, Sample.stored("P", withoutInputCables()), null);

        assertThat(shown(robot, "#exportInvalid")).isTrue();
        assertThat(robot.lookup("#exportPdfStart").queryAs(Button.class).isDisabled()).isTrue();
    }

    @Test
    void aFailedSaveBeforeTheExportShowsTheErrorAndKeepsTheDialogReadyForAnotherTry(FxRobot robot) throws Exception {
        ExportDialog dialog = open(robot, Sample.stored("P", Sample.content()), (onSaved, onFailed) -> onFailed.accept(""));

        onFx(robot, () -> robot.lookup(".button").queryAllAs(Button.class).stream()
                .filter(b -> messages.get("editor.export.saveAndExport").equals(b.getText())).findFirst().orElseThrow()
                .fire());

        await(() -> present(robot, "#exportError") && shown(robot, "#exportError"));
        assertThat(text(robot, "#exportError")).isEqualTo(messages.get("editor.export.saveFailed"));
        assertThat(dialog.isShowing()).as("the dialog stays open").isTrue();
        assertThat(robot.lookup("#exportPdfStart").queryAs(Button.class).isDisabled()).isFalse();
        assertThat(robot.lookup(".button").queryAllAs(Button.class).stream()
                .filter(b -> messages.get("editor.export.saveAndExport").equals(b.getText()))
                .allMatch(b -> !b.isDisabled())).as("save and export can be tried again").isTrue();
        assertThat(robot.lookup(".button").queryAllAs(Button.class).stream()
                .filter(b -> messages.get("common.cancel").equals(b.getText()))
                .allMatch(b -> !b.isDisabled())).as("not stuck busy").isTrue();
    }

    @Test
    void cancelClosesTheDialog(FxRobot robot) throws Exception {
        ExportDialog dialog = open(robot, Sample.stored("P", Sample.content()), null);

        onFx(robot, () -> robot.lookup(".button").queryAllAs(Button.class).stream()
                .filter(b -> messages.get("common.cancel").equals(b.getText())).findFirst().orElseThrow().fire());

        await(() -> !dialog.isShowing());
    }
}
