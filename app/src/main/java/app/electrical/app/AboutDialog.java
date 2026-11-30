package app.electrical.app;

import app.electrical.app.i18n.Messages;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/** The About dialog: application name, version and commit, licence and the repository link. */
final class AboutDialog extends Dialog<Void> {

    static final String REPOSITORY = "https://github.com/szelenko/electrical-java";

    AboutDialog(Messages messages, Window owner, Documentation documentation) {
        if (owner != null) {
            initOwner(owner);
        }
        setTitle(messages.get("about.title"));
        getDialogPane().setId("aboutDialog");
        getDialogPane().getButtonTypes().add(new ButtonType(messages.get("common.close"),
                ButtonData.CANCEL_CLOSE));

        Label name = new Label(messages.get("app.title"));
        name.getStyleClass().add("title-3");
        name.setId("aboutName");
        AppVersion version = AppVersion.load();
        String versionText = version.version().isEmpty() ? messages.get("about.versionUnknown")
                : version.commit().isEmpty() ? messages.get("footer.version", "version", version.version())
                : messages.get("footer.versionCommit", "version", version.version(), "commit", version.commit());
        Label versionLabel = new Label(versionText);
        versionLabel.setId("aboutVersion");
        Label licence = new Label(messages.get("about.licence"));
        licence.setId("aboutLicence");
        Hyperlink repository = new Hyperlink(REPOSITORY);
        repository.setId("aboutRepository");
        repository.setOnAction(e -> documentation.openLink(REPOSITORY));
        VBox content = new VBox(8, name, versionLabel, licence, repository);
        content.setPadding(new Insets(8, 16, 8, 16));
        getDialogPane().setContent(content);
    }
}
