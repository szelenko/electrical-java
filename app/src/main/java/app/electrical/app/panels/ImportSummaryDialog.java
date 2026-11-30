package app.electrical.app.panels;

import app.electrical.app.i18n.Messages;
import app.electrical.core.storage.ImportItem;
import java.util.List;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/** "Imported N, failed M" with a scrollable list: file and new name, or file and the reason it failed. */
final class ImportSummaryDialog extends Dialog<Void> {

    ImportSummaryDialog(Messages messages, Window owner, List<ImportItem> items) {
        initOwner(owner);
        setTitle(messages.get("panels.import.summaryTitle"));
        getDialogPane().getButtonTypes().add(new ButtonType(messages.get("common.close"), ButtonData.CANCEL_CLOSE));
        getDialogPane().setId("importSummaryDialog");

        long imported = items.stream().filter(i -> i.imported().isPresent()).count();
        Label summary = new Label(messages.get("panels.import.summary",
                "imported", String.valueOf(imported), "failed", String.valueOf(items.size() - imported)));
        summary.setId("importSummary");

        VBox list = new VBox(4);
        for (ImportItem item : items) {
            Label row = new Label(item.imported()
                    .map(p -> messages.get("panels.import.imported", "source", item.source(), "name", p.name()))
                    .orElseGet(() -> messages.get("panels.import.failed", "source", item.source(),
                            "reason", StoreErrors.describe(messages, item.failure().orElseThrow()))));
            row.setWrapText(true);
            row.setMaxWidth(520);
            if (item.failure().isPresent()) {
                row.getStyleClass().add("error-text");
            }
            list.getChildren().add(row);
        }
        ScrollPane scroll = new ScrollPane(list);
        scroll.setId("importSummaryList");
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(260);
        scroll.setPrefViewportWidth(540);
        getDialogPane().setContent(new VBox(8, summary, scroll));
    }
}
