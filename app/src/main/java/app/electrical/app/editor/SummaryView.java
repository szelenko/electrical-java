package app.electrical.app.editor;

import app.electrical.app.i18n.Messages;
import app.electrical.core.model.PanelContent;
import app.electrical.core.shortcircuit.ShortCircuit;
import app.electrical.core.summary.PanelSummary;
import java.util.List;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** The content table of the panel on screen (the web {@code PanelSummary}): the sections the PDF table is built from. */
final class SummaryView extends VBox {

    SummaryView(Messages messages, PanelContent content, List<ShortCircuit> shortCircuits) {
        super(6);
        setPadding(new Insets(8));
        setId("panelSummary");
        for (PanelSummary.Section section : PanelSummary.build(content, shortCircuits, messages::get)) {
            Label heading = new Label(section.heading());
            heading.getStyleClass().add("title-4");
            getChildren().add(heading);
            section.notes().forEach(note -> getChildren().add(new Label(note)));
            section.alert().ifPresent(alert -> {
                Label label = new Label(alert);
                label.getStyleClass().add("error-text");
                getChildren().add(label);
            });
            if (section.items().isEmpty()) {
                section.empty().ifPresent(text -> getChildren().add(new Label(text)));
            }
            for (PanelSummary.Item item : section.items()) {
                add(item, 0);
            }
        }
    }

    private void add(PanelSummary.Item item, int depth) {
        Label label = new Label("• " + item.text());
        label.setWrapText(true);
        label.setPadding(new Insets(0, 0, 0, 14.0 * depth));
        getChildren().add(label);
        for (PanelSummary.Group group : item.groups()) {
            group.heading().ifPresent(heading -> {
                Label h = new Label(heading);
                h.setStyle("-fx-font-weight: bold;");
                h.setPadding(new Insets(0, 0, 0, 14.0 * (depth + 1)));
                getChildren().add(h);
            });
            if (group.items().isEmpty()) {
                group.empty().ifPresent(text -> {
                    Label l = new Label(text);
                    l.setPadding(new Insets(0, 0, 0, 14.0 * (depth + 1)));
                    getChildren().add(l);
                });
            }
            group.items().forEach(sub -> add(sub, depth + 1));
        }
    }
}
