package app.electrical.app.testing;

import java.util.ArrayList;
import java.util.List;
import javafx.application.Platform;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import org.testfx.api.FxRobot;
import org.testfx.util.WaitForAsyncUtils;

/** Helpers to drive the main menu bar (its items are not nodes, so {@code lookup} does not find them). */
public final class Menus {

    private Menus() {
    }

    public static MenuBar bar(FxRobot robot) {
        return robot.lookup("#menuBar").queryAs(MenuBar.class);
    }

    /** The menu item (or menu) with the id anywhere in the bar, or null. */
    public static MenuItem find(FxRobot robot, String id) {
        for (Menu menu : bar(robot).getMenus()) {
            MenuItem found = find(menu, id);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static MenuItem find(MenuItem item, String id) {
        if (id.equals(item.getId())) {
            return item;
        }
        if (item instanceof Menu menu) {
            for (MenuItem child : menu.getItems()) {
                MenuItem found = find(child, id);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    public static MenuItem item(FxRobot robot, String id) {
        MenuItem found = find(robot, id);
        if (found == null) {
            throw new AssertionError("No menu item with id " + id);
        }
        return found;
    }

    public static boolean present(FxRobot robot, String id) {
        return find(robot, id) != null;
    }

    public static boolean disabled(FxRobot robot, String id) {
        return item(robot, id).isDisable();
    }

    /**
     * Fires the item on the FX thread like a click on it (nothing happens when it is disabled). It does not wait for the
     * action to finish: an action may open a modal dialog (a nested event loop), so callers await what they expect.
     */
    public static void fire(FxRobot robot, String id) {
        MenuItem item = item(robot, id);
        Platform.runLater(() -> {
            if (!item.isDisable()) {
                item.fire();
            }
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    /** The ids of the direct children of a menu, in order (separators are left out). */
    public static List<String> ids(FxRobot robot, String menuId) {
        Menu menu = (Menu) item(robot, menuId);
        List<String> ids = new ArrayList<>();
        for (MenuItem child : menu.getItems()) {
            if (child.getId() != null) {
                ids.add(child.getId());
            }
        }
        return ids;
    }
}
