package app.electrical.app.panels;

import static app.electrical.app.testing.Fx.onFx;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.i18n.Messages;
import app.electrical.app.testing.Sample;
import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelMetadata;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.storage.ImportItem;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/** The import result list: counts, one row per item, failed rows marked. */
@ExtendWith(ApplicationExtension.class)
class ImportSummaryDialogTest {

    private final Messages messages = new Messages();

    @Start
    void start(Stage stage) {
        // the FX toolkit is needed to build controls
    }

    private static ImportItem ok(String source, String name) {
        StoredPanel p = new StoredPanel(new Panel(Sample.PANEL_ID, name, Sample.content()),
                PanelMetadata.created(Instant.parse("2026-01-01T00:00:00Z")));
        return new ImportItem(source, Optional.of(p), Optional.empty());
    }

    private static ImportItem failed(String source) {
        return new ImportItem(source, Optional.empty(), Optional.of(new IllegalStateException("boom")));
    }

    private ImportSummaryDialog build(FxRobot robot, List<ImportItem> items) {
        AtomicReference<ImportSummaryDialog> ref = new AtomicReference<>();
        onFx(robot, () -> ref.set(new ImportSummaryDialog(messages, null, items)));
        return ref.get();
    }

    private static List<Label> rows(ImportSummaryDialog dialog) {
        ScrollPane scroll = (ScrollPane) dialog.getDialogPane().lookup("#importSummaryList");
        return ((VBox) scroll.getContent()).getChildren().stream().map(n -> (Label) n).toList();
    }

    @Test
    void theSummaryCountsImportedAndFailedItemsAndEveryItemHasARow(FxRobot robot) {
        ImportSummaryDialog dialog = build(robot, List.of(ok("a.json", "Щит"), failed("b.json"), ok("c.json", "Інший")));

        Label summary = (Label) dialog.getDialogPane().lookup("#importSummary");
        assertThat(summary.getText()).isEqualTo(messages.get("panels.import.summary", "imported", "2", "failed", "1"));
        assertThat(rows(dialog)).hasSize(3);
        assertThat(rows(dialog).get(0).getText())
                .isEqualTo(messages.get("panels.import.imported", "source", "a.json", "name", "Щит"));
    }

    @Test
    void onlyFailedRowsAreMarkedAsErrors(FxRobot robot) {
        ImportSummaryDialog dialog = build(robot, List.of(ok("a.json", "A"), failed("b.json")));

        assertThat(rows(dialog).get(0).getStyleClass()).doesNotContain("error-text");
        assertThat(rows(dialog).get(1).getStyleClass()).contains("error-text");
        assertThat(rows(dialog).get(1).getText()).contains("b.json");
    }

    @Test
    void anEmptyResultShowsZeroCountsAndNoRows(FxRobot robot) {
        ImportSummaryDialog dialog = build(robot, List.of());

        Label summary = (Label) dialog.getDialogPane().lookup("#importSummary");
        assertThat(summary.getText()).isEqualTo(messages.get("panels.import.summary", "imported", "0", "failed", "0"));
        assertThat(rows(dialog)).isEmpty();
    }
}
