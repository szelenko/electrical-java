package app.electrical.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

/** Headless smoke tests (Monocle): the window starts and the panel list / trash flows work end to end. */
@ExtendWith(ApplicationExtension.class)
class ElectricalAppSmokeTest {

    @Start
    void start(Stage stage) throws IOException {
        // every test gets its own empty data directory (under build/, never the user's real one)
        Path base = Path.of(System.getProperty("electrical.data.dir"));
        Files.createDirectories(base);
        System.setProperty("electrical.data.dir", Files.createTempDirectory(base, "run").toString());
        new ElectricalApp().start(stage);
    }

    private static void await(BooleanSupplier condition) throws TimeoutException {
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, condition::getAsBoolean);
    }

    private static boolean present(FxRobot robot, String query) {
        return robot.lookup(query).tryQuery().isPresent();
    }

    private static String text(FxRobot robot, String query) {
        return robot.lookup(query).queryLabeled().getText();
    }

    private static void clickDialogButton(FxRobot robot, String text) {
        Node dialog = robot.lookup("#confirmDialog").queryAs(Node.class);
        Button button = robot.from(dialog).lookup(".button").queryAllAs(Button.class).stream()
                .filter(b -> text.equals(b.getText())).findFirst().orElseThrow();
        robot.clickOn(button);
    }

    private void createPanel(FxRobot robot, String name) throws TimeoutException {
        await(() -> !robot.lookup("#createButton").queryButton().isDisabled());
        robot.clickOn("#createButton");
        await(() -> present(robot, "#nameField"));
        robot.interact(() -> robot.lookup("#nameField").queryAs(TextField.class).setText(name));
        robot.clickOn("#nameSubmit");
    }

    @Test
    void showsAWindowWithTheLocalisedTitle(FxRobot robot) {
        assertThat(robot.listWindows()).filteredOn(Window::isShowing).filteredOn(Stage.class::isInstance)
                .extracting(w -> ((Stage) w).getTitle()).contains("Конструктор електрощитів");
    }

    @Test
    void theWindowHasAScene(FxRobot robot) {
        Window window = robot.listWindows().stream().filter(Window::isShowing).findFirst().orElseThrow();

        assertThat(window.getScene()).isNotNull();
        assertThat(window.getWidth()).isPositive();
    }

    @Test
    void anEmptyStorageShowsTheEmptyMessage(FxRobot robot) throws Exception {
        await(() -> present(robot, "#emptyMessage"));

        assertThat(text(robot, "#emptyMessage")).isEqualTo("У вас ще немає щитів. Створіть перший.");
    }

    @Test
    void creatingAPanelOpensItInTheEditor(FxRobot robot) throws Exception {
        createPanel(robot, "  Щит 1 ");

        await(() -> present(robot, "#editorPanelName"));
        assertThat(text(robot, "#editorPanelName")).isEqualTo("Щит 1");
        await(() -> present(robot, "#toggleSummary"));
        robot.clickOn("#toggleSummary");
        await(() -> present(robot, "#panelSummary"));
        Node summary = robot.lookup("#panelSummary").query();
        assertThat(robot.from(summary).lookup(".label").queryAllAs(Label.class)).extracting(Label::getText)
                .contains("Вхідні кабелі", "Вихідні кабелі", "DIN-рейки", "КЗ не виявлено");
    }

    @Test
    void aDuplicateNameKeepsTheDialogOpenWithTheConflictMessage(FxRobot robot) throws Exception {
        createPanel(robot, "Щит");
        await(() -> present(robot, "#backButton"));
        robot.clickOn("#backButton");
        createPanel(robot, "щит");

        await(() -> present(robot, "#nameError") && robot.lookup("#nameError").query().isVisible());
        assertThat(text(robot, "#nameError")).isEqualTo("Щит із такою назвою вже існує. Оберіть іншу назву.");
        assertThat(present(robot, "#nameField")).isTrue();
    }

    @Test
    void aPanelGoesToTheTrashAndComesBack(FxRobot robot) throws Exception {
        createPanel(robot, "Щит");
        await(() -> present(robot, "#backButton"));
        robot.clickOn("#backButton");
        await(() -> present(robot, "#trashButton"));

        robot.clickOn("#trashButton");
        await(() -> present(robot, "#confirmDialog"));
        clickDialogButton(robot, "Видалити");
        await(() -> present(robot, "#emptyMessage"));

        robot.clickOn("#navTrash");
        await(() -> present(robot, "#restoreButton"));
        robot.clickOn("#restoreButton");
        await(() -> present(robot, "#emptyMessage"));
        assertThat(text(robot, "#emptyMessage")).isEqualTo("Кошик порожній.");

        robot.clickOn("#navPanels");
        await(() -> present(robot, "#trashButton"));
        assertThat(robot.lookup(".panel-name").queryAllAs(Node.class)).hasSize(1);
    }

    @Test
    void deletingForeverAsksForConfirmationAndCancelKeepsThePanel(FxRobot robot) throws Exception {
        createPanel(robot, "Щит");
        await(() -> present(robot, "#backButton"));
        robot.clickOn("#backButton");
        await(() -> present(robot, "#trashButton"));
        robot.clickOn("#trashButton");
        await(() -> present(robot, "#confirmDialog"));
        clickDialogButton(robot, "Видалити");
        robot.clickOn("#navTrash");
        await(() -> present(robot, "#deleteForeverButton"));

        robot.clickOn("#deleteForeverButton");
        await(() -> present(robot, "#confirmDialog"));
        clickDialogButton(robot, "Скасувати");

        assertThat(present(robot, "#deleteForeverButton")).isTrue();
    }

    @Test
    void switchingTheLanguageRebuildsTheTexts(FxRobot robot) throws Exception {
        await(() -> present(robot, "#emptyMessage"));

        robot.interact(() -> {
            @SuppressWarnings("unchecked")
            ComboBox<java.util.Locale> box = robot.lookup("#languageBox").queryAs(ComboBox.class);
            box.getSelectionModel().select(app.electrical.app.i18n.Messages.EN);
        });

        await(() -> "My panels".equals(robot.lookup("#navPanels").queryAs(ToggleButton.class).getText()));
        await(() -> present(robot, "#emptyMessage"));
        assertThat(text(robot, "#emptyMessage")).isEqualTo("You have no panels yet. Create the first one.");
    }
}
