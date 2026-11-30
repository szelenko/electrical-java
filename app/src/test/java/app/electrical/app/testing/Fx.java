package app.electrical.app.testing;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import org.testfx.api.FxRobot;
import org.testfx.util.WaitForAsyncUtils;

/** Small helpers shared by the headless UI tests: waiting without sleeps and querying by id. */
public final class Fx {

    private static final int TIMEOUT_SECONDS = 15;

    private Fx() {
    }

    /** Waits (polling, no fixed sleep) until the condition holds; fails with a timeout otherwise. */
    public static void await(BooleanSupplier condition) throws TimeoutException {
        WaitForAsyncUtils.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS, condition::getAsBoolean);
    }

    public static boolean present(FxRobot robot, String query) {
        return robot.lookup(query).tryQuery().isPresent();
    }

    public static String text(FxRobot robot, String query) {
        return robot.lookup(query).queryLabeled().getText();
    }

    /** Runs {@code action} on the FX thread and waits until it and the events it caused are done. */
    public static void onFx(FxRobot robot, Runnable action) {
        robot.interact(action::run);
        WaitForAsyncUtils.waitForFxEvents();
    }

    /** Shows a node in a new stage (so that skins and styles exist) and waits until it is on screen. */
    public static void show(FxRobot robot, javafx.scene.Parent root) {
        onFx(robot, () -> {
            javafx.stage.Stage stage = new javafx.stage.Stage();
            stage.setScene(new javafx.scene.Scene(root, 800, 600));
            stage.show();
        });
    }

    /** Restores a system property to its earlier value (removes it when it was not set). */
    public static void restoreProperty(String key, String previous) {
        if (previous == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, previous);
        }
    }
}
