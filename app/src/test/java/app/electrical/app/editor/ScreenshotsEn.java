package app.electrical.app.editor;

import app.electrical.app.i18n.Messages;
import javafx.stage.Stage;
import org.testfx.framework.junit5.Start;

/** The English screenshots (docs/images/en). */
class ScreenshotsEn extends ScreenshotsBase {

    ScreenshotsEn() {
        super(Messages.EN);
    }

    @Start
    void start(Stage stage) throws Exception {
        begin(stage);
    }

    @org.junit.jupiter.api.Test
    void generateAll(org.testfx.api.FxRobot robot) throws Exception {
        generate(robot);
    }
}
