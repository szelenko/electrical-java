package app.electrical.app;

import static app.electrical.app.testing.Fx.await;
import static app.electrical.app.testing.Fx.onFx;
import static app.electrical.app.testing.Fx.present;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.i18n.Messages;
import app.electrical.app.testing.Fx;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/** The Help button and F1 with no documentation installed: the "not found" notice with the expected path. */
@ExtendWith(ApplicationExtension.class)
class HelpDialogTest {

    private final Messages messages = new Messages();
    private String previousData;
    private String previousDocs;
    private Path emptyDocs;

    @Start
    void start(Stage stage) throws IOException {
        previousData = System.getProperty("electrical.data.dir");
        previousDocs = System.getProperty(Documentation.DIRECTORY_PROPERTY);
        Path base = Path.of(previousData);
        Files.createDirectories(base);
        System.setProperty("electrical.data.dir", Files.createTempDirectory(base, "help").toString());
        emptyDocs = Files.createTempDirectory(base, "docs");
        System.setProperty(Documentation.DIRECTORY_PROPERTY, emptyDocs.toString());
        new ElectricalApp().start(stage);
    }

    @AfterEach
    void restore() {
        Fx.restoreProperty("electrical.data.dir", previousData);
        Fx.restoreProperty(Documentation.DIRECTORY_PROPERTY, previousDocs);
    }

    private String noticeText(FxRobot robot) {
        return robot.lookup("#helpDialog").queryAs(DialogPane.class).getContentText();
    }

    @Test
    void theHelpButtonShowsTheNotFoundNoticeWithTheIndexPath(FxRobot robot) throws Exception {
        await(() -> present(robot, "#helpButton"));

        robot.clickOn("#helpButton");

        await(() -> present(robot, "#helpDialog"));
        assertThat(noticeText(robot)).isEqualTo(messages.get("help.notFound", "path",
                emptyDocs.toAbsolutePath().resolve("index.html").toString()));
    }

    @Test
    void f1ShowsTheSameNoticeFromEveryScreen(FxRobot robot) throws Exception {
        await(() -> present(robot, "#helpButton"));

        robot.press(KeyCode.F1).release(KeyCode.F1);

        await(() -> present(robot, "#helpDialog"));
        assertThat(noticeText(robot)).contains(emptyDocs.toAbsolutePath().resolve("index.html").toString());
    }

    @Test
    void theNoticeFollowsTheLanguageAndLooksForTheEnglishStartPage(FxRobot robot) throws Exception {
        await(() -> present(robot, "#languageBox"));
        onFx(robot, () -> {
            @SuppressWarnings("unchecked")
            ComboBox<java.util.Locale> box = robot.lookup("#languageBox").queryAs(ComboBox.class);
            box.getSelectionModel().select(Messages.EN);
        });
        await(() -> "Help".equals(robot.lookup("#helpButton").queryLabeled().getText()));

        robot.clickOn("#helpButton");

        await(() -> present(robot, "#helpDialog"));
        Messages english = new Messages();
        english.setLocale(Messages.EN);
        assertThat(noticeText(robot)).isEqualTo(english.get("help.notFound", "path",
                emptyDocs.toAbsolutePath().resolve("en").resolve("index.html").toString()));
    }

    @Test
    void aFolderWithOnlyTheOtherLanguageStillCountsAsNotFound(FxRobot robot) throws Exception {
        // only the English start page exists, the current language is Ukrainian
        Files.createDirectories(emptyDocs.resolve("en"));
        Files.writeString(emptyDocs.resolve("en").resolve("index.html"), "<html></html>");
        await(() -> present(robot, "#helpButton"));

        robot.clickOn("#helpButton");

        await(() -> present(robot, "#helpDialog"));
        assertThat(noticeText(robot)).contains(emptyDocs.toAbsolutePath().resolve("index.html").toString());
    }
}
