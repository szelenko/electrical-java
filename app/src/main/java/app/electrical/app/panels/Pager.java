package app.electrical.app.panels;

import app.electrical.app.i18n.Messages;
import java.util.function.IntConsumer;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignC;

/** Previous / next page buttons with "Page x of y"; empty (and unmanaged) when there is a single page. */
final class Pager extends HBox {

    Pager(Messages messages, int page, int pages, IntConsumer onChange) {
        super(8);
        setAlignment(Pos.CENTER);
        setId("pager");
        if (pages <= 1) {
            setVisible(false);
            setManaged(false);
            return;
        }
        Button previous = new Button(messages.get("common.back"), new FontIcon(MaterialDesignC.CHEVRON_LEFT));
        previous.setId("pagerPrevious");
        previous.setDisable(page <= 1);
        previous.setOnAction(e -> onChange.accept(page - 1));
        Button next = new Button(messages.get("common.next"), new FontIcon(MaterialDesignC.CHEVRON_RIGHT));
        next.setId("pagerNext");
        next.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
        next.setDisable(page >= pages);
        next.setOnAction(e -> onChange.accept(page + 1));
        getChildren().addAll(previous, new Label(messages.get("panels.pagination.page", "page", page, "pages", pages)),
                next);
    }
}
