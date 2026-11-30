package app.electrical.app.editor;

import static app.electrical.app.testing.Fx.await;
import static app.electrical.app.testing.Fx.onFx;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import app.electrical.app.Background;
import app.electrical.app.i18n.Messages;
import app.electrical.app.settings.WindowSize;
import app.electrical.app.testing.Sample;
import app.electrical.core.editor.EditorSession;
import app.electrical.core.geometry.SchematicPalette;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.StoredPanel;
import java.util.List;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Pane;
import javafx.stage.Screen;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/** The add-element dialog: the remembered size, and the cards (uniform size, reasons on disabled ones). */
@ExtendWith(ApplicationExtension.class)
class AddElementDialogTest {

    private static final String TOOLTIP_KEY = "javafx.scene.control.Tooltip";

    private final Messages messages = new Messages();
    private Stage owner;

    @Start
    void start(Stage stage) {
        owner = stage;
        stage.setScene(new javafx.scene.Scene(new Pane(), 400, 300));
        stage.show();
    }

    private EditorModel model(PanelContent content) {
        EditorSession session = new EditorSession(content, false);
        StoredPanel stored = Sample.stored("test", content);
        EditorModel.Analysis analysis = EditorModel.Analysis.of(content);
        return new EditorModel(messages, new Background(), stored, session, analysis,
                EditorModel.snapshotOf(messages.texts(), content, analysis.shortCircuitWires(), SchematicPalette.LIGHT));
    }

    private static PanelContent withoutRails() {
        PanelContent content = Sample.content();
        return new PanelContent(content.railWidthModules(), content.inputCableSide(), content.outputCableSide(),
                content.inputCables(), content.outputCables(), content.terminalRow(), content.bottomTerminalRow(),
                List.of(), List.of());
    }

    private AddElementDialog open(FxRobot robot, PanelContent content, ObjectProperty<WindowSize> remembered)
            throws Exception {
        AddElementDialog[] dialog = new AddElementDialog[1];
        onFx(robot, () -> {
            dialog[0] = new AddElementDialog(model(content), owner, remembered);
            dialog[0].show();
        });
        await(() -> dialog[0].isShowing() && robot.lookup(".add-card").tryQuery().isPresent());
        return dialog[0];
    }

    private Stage stageOf(AddElementDialog dialog) {
        return (Stage) dialog.getDialogPane().getScene().getWindow();
    }

    private static String tooltipOf(Node node) {
        Object tooltip = node.getProperties().get(TOOLTIP_KEY);
        return tooltip instanceof Tooltip t ? t.getText() : null;
    }

    // ---- remembered size ----

    @Test
    void openedAndClosedWithoutResizingItRemembersNothing(FxRobot robot) throws Exception {
        ObjectProperty<WindowSize> remembered = new SimpleObjectProperty<>(WindowSize.UNSET);
        AddElementDialog dialog = open(robot, Sample.content(), remembered);

        onFx(robot, dialog::close);

        assertThat(remembered.get()).isEqualTo(WindowSize.UNSET);
    }

    @Test
    void resizingTheDialogRemembersTheNewSizeOnClose(FxRobot robot) throws Exception {
        ObjectProperty<WindowSize> remembered = new SimpleObjectProperty<>(WindowSize.UNSET);
        AddElementDialog dialog = open(robot, Sample.content(), remembered);

        onFx(robot, () -> {
            stageOf(dialog).setWidth(640);
            stageOf(dialog).setHeight(480);
        });
        onFx(robot, dialog::close);

        assertThat(remembered.get()).isEqualTo(new WindowSize(640, 480));
    }

    @Test
    void aMaximisedDialogDoesNotOverwriteTheRememberedSize(FxRobot robot) throws Exception {
        ObjectProperty<WindowSize> remembered = new SimpleObjectProperty<>(new WindowSize(700, 500));
        AddElementDialog dialog = open(robot, Sample.content(), remembered);

        onFx(robot, () -> {
            stageOf(dialog).setMaximized(true);
            stageOf(dialog).setWidth(1500);
            stageOf(dialog).setHeight(900);
        });
        onFx(robot, () -> stageOf(dialog).setMaximized(true));
        await(() -> stageOf(dialog).isMaximized());
        onFx(robot, dialog::close);

        assertThat(remembered.get()).isEqualTo(new WindowSize(700, 500));
    }

    @Test
    void aRememberedSizeIsRestoredWhenTheDialogOpens(FxRobot robot) throws Exception {
        ObjectProperty<WindowSize> remembered = new SimpleObjectProperty<>(new WindowSize(700, 500));

        AddElementDialog dialog = open(robot, Sample.content(), remembered);

        assertThat(stageOf(dialog).getWidth()).isCloseTo(700, within(1.0));
        assertThat(stageOf(dialog).getHeight()).isCloseTo(500, within(1.0));
    }

    @Test
    void aRestoredSizeIsCappedAtTheScreenAndTheStoredValueStaysUntilTheUserResizes(FxRobot robot) throws Exception {
        ObjectProperty<WindowSize> remembered = new SimpleObjectProperty<>(new WindowSize(90_000, 90_000));
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();

        AddElementDialog dialog = open(robot, Sample.content(), remembered);

        assertThat(stageOf(dialog).getWidth()).isLessThanOrEqualTo(screen.getWidth() + 1);
        assertThat(stageOf(dialog).getHeight()).isLessThanOrEqualTo(screen.getHeight() + 1);
        onFx(robot, dialog::close);
        assertThat(remembered.get()).isEqualTo(new WindowSize(90_000, 90_000));
    }

    @Test
    void aTinyRememberedSizeIsRaisedToTheMinimum(FxRobot robot) throws Exception {
        ObjectProperty<WindowSize> remembered = new SimpleObjectProperty<>(new WindowSize(50, 40));

        AddElementDialog dialog = open(robot, Sample.content(), remembered);

        assertThat(stageOf(dialog).getWidth()).isGreaterThanOrEqualTo(420 - 1);
        assertThat(stageOf(dialog).getHeight()).isGreaterThanOrEqualTo(320 - 1);
    }

    // ---- cards ----

    @Test
    void everyCardHasTheSameSizeWhetherEnabledOrDisabled(FxRobot robot) throws Exception {
        // no rail: the device cards are disabled, the cable-independent ones are not
        open(robot, withoutRails(), new SimpleObjectProperty<>(WindowSize.UNSET));

        List<Button> cards = robot.lookup(".add-card").queryAllAs(Button.class).stream().toList();

        assertThat(cards).hasSizeGreaterThan(10);
        assertThat(cards).anyMatch(Button::isDisabled).anyMatch(b -> !b.isDisabled());
        for (Button card : cards) {
            assertThat(card.getWidth()).as(card.getId()).isEqualTo(150);
            assertThat(card.getHeight()).as(card.getId()).isEqualTo(215);
        }
    }

    @Test
    void aDisabledCardShowsItsReasonAndCarriesTheFullReasonInATooltip(FxRobot robot) throws Exception {
        open(robot, withoutRails(), new SimpleObjectProperty<>(WindowSize.UNSET));
        Button breaker = robot.lookup("#add-breaker").queryAs(Button.class);

        assertThat(breaker.isDisabled()).isTrue();
        String reason = messages.get("editor.reason.addRailFirst");
        // a disabled node shows no tooltip: the wrapper around the card has it
        assertThat(tooltipOf(breaker.getParent())).isEqualTo(reason);
        assertThat(robot.from(breaker).lookup(".error-text").queryLabeled().getText()).isEqualTo(reason);
    }

    @Test
    void anEnabledCardHasNoReasonAndATitleTooltipAndIsClickable(FxRobot robot) throws Exception {
        open(robot, Sample.content(), new SimpleObjectProperty<>(WindowSize.UNSET));
        Button breaker = robot.lookup("#add-breaker").queryAs(Button.class);

        assertThat(breaker.isDisabled()).isFalse();
        assertThat(breaker.getTooltip().getText()).isEqualTo(messages.get("editor.toolbar.addBreakerTitle"));
        assertThat(robot.from(breaker).lookup(".error-text").tryQuery()).isEmpty();
    }

    @Test
    void clickingAnEnabledCardAddsTheElementAndClosesTheDialog(FxRobot robot) throws Exception {
        PanelContent content = Sample.content();
        EditorModel model = model(content);
        AddElementDialog[] dialog = new AddElementDialog[1];
        onFx(robot, () -> {
            dialog[0] = new AddElementDialog(model, owner, new SimpleObjectProperty<>(WindowSize.UNSET));
            dialog[0].show();
        });
        await(() -> robot.lookup("#add-breaker").tryQuery().isPresent());
        int before = model.content().rails().get(0).elements().size();

        onFx(robot, () -> robot.lookup("#add-breaker").queryAs(Button.class).fire());

        await(() -> !dialog[0].isShowing());
        assertThat(model.content().rails().get(0).elements()).hasSize(before + 1);
    }

    @Test
    void clickingADisabledCardDoesNothing(FxRobot robot) throws Exception {
        EditorModel model = model(withoutRails());
        AddElementDialog[] dialog = new AddElementDialog[1];
        onFx(robot, () -> {
            dialog[0] = new AddElementDialog(model, owner, new SimpleObjectProperty<>(WindowSize.UNSET));
            dialog[0].show();
        });
        await(() -> robot.lookup("#add-breaker").tryQuery().isPresent());

        onFx(robot, () -> robot.lookup("#add-breaker").queryAs(Button.class).fire());

        assertThat(dialog[0].isShowing()).isTrue();
        assertThat(model.content().rails()).isEmpty();
    }

    @Test
    void theThreePhaseModeRebuildsTheCardsWithTheThreePhaseBusbars(FxRobot robot) throws Exception {
        open(robot, Sample.content(), new SimpleObjectProperty<>(WindowSize.UNSET));
        assertThat(robot.lookup("#add-busbar-L").tryQuery()).isPresent();

        onFx(robot, () -> robot.lookup("#phaseMode3").queryAs(javafx.scene.control.ToggleButton.class).setSelected(true));

        assertThat(robot.lookup("#add-busbar-L3").tryQuery()).isPresent();
        assertThat(robot.lookup("#add-busbar-L3N").tryQuery()).isPresent();
        assertThat(robot.lookup("#add-busbar-L").tryQuery()).isEmpty();
    }

    @Test
    void noCardTextIsAMissingTranslation(FxRobot robot) throws Exception {
        open(robot, Sample.content(), new SimpleObjectProperty<>(WindowSize.UNSET));

        var texts = robot.lookup(".label").queryAllAs(javafx.scene.control.Label.class).stream()
                .map(javafx.scene.control.Label::getText).toList();

        assertThat(texts).isNotEmpty().noneMatch(t -> t != null && t.startsWith("!") && t.endsWith("!"));
    }
}
