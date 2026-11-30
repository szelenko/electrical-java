package app.electrical.app.editor;

import app.electrical.app.ElectricalApp;
import app.electrical.app.i18n.Messages;
import app.electrical.app.settings.AppSettings;
import app.electrical.app.settings.SettingsFile;
import app.electrical.app.settings.ThemeChoice;
import app.electrical.app.settings.ThemeMode;
import app.electrical.app.settings.ThemePalette;
import app.electrical.app.settings.WindowSize;
import app.electrical.app.testing.Menus;
import app.electrical.core.editor.ItemRef;
import app.electrical.core.editor.RailCommands;
import app.electrical.core.format.PanelCodec;
import app.electrical.core.geometry.Pt;
import app.electrical.core.geometry.Terminals;
import app.electrical.core.model.Device;
import app.electrical.core.model.Element;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.PanelMetadata;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Rail;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.model.WireColour;
import app.electrical.core.storage.PanelStore;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import javafx.scene.Node;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Menu;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.util.WaitForAsyncUtils;

/**
 * Generates the screenshots of the user documentation (docs/images/{uk,en}) with the real application running
 * headless (Monocle): a temporary data directory seeded with demo panels, a fixed 1440 x 900 window, scene snapshots
 * of the real screens. Run with {@code ./gradlew :app:screenshots}; tagged so that {@code check} never runs it.
 */
@Tag("screenshots")
@ExtendWith(ApplicationExtension.class)
abstract class ScreenshotsBase {

    private static final int WIDTH = 1440;
    private static final int HEIGHT = 900;

    /** The base directory of the temporary data directories, read before any test changes the property. */
    private static final Path DATA_BASE = Path.of(System.getProperty("electrical.data.dir"));

    private final Locale locale;
    private final boolean uk;
    private Path outDir;
    private Path dataDir;
    private Stage stage;
    private DemoPanel demo;
    private String demoPanelId;
    private String demoName;
    private final List<String> written = new ArrayList<>();

    ScreenshotsBase(Locale locale) {
        this.locale = locale;
        this.uk = locale.getLanguage().equals("uk");
    }

    private String t(String ukText, String enText) {
        return uk ? ukText : enText;
    }

    // ---- setup ----

    /** Called from the {@code @Start} method of the concrete class (the extension does not look in superclasses). */
    void begin(Stage primary) throws Exception {
        this.stage = primary;
        Files.createDirectories(DATA_BASE);
        dataDir = Files.createTempDirectory(DATA_BASE, "shots-" + locale.getLanguage() + "-");
        outDir = Path.of(System.getProperty("electrical.screenshots.dir")).resolve(locale.getLanguage());
        seed();
        new SettingsFile(dataDir).save(new AppSettings(new ThemeChoice(ThemeMode.LIGHT, ThemePalette.BLUE), locale, 1,
                false, WindowSize.UNSET, true, 0, ""));
        System.setProperty("electrical.data.dir", dataDir.toString());
        new ElectricalApp().start(primary);
        primary.setX(0);
        primary.setY(0);
        primary.setWidth(WIDTH);
        primary.setHeight(HEIGHT);
    }

    /** A clock the seeding moves by hand, so the dates in the screenshots are fixed. */
    private static final class StepClock extends Clock {
        private Instant now = Instant.parse("2026-11-20T09:00:00Z");

        void set(String instant) {
            now = Instant.parse(instant);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private void seed() throws Exception {
        StepClock clock = new StepClock();
        try (PanelStore store = PanelStore.open(dataDir, clock)) {
            clock.set("2026-11-12T16:20:00Z");
            store.create(t("Теплиця", "Greenhouse"));
            String old = store.create(t("Старий щит", "Old panel")).id();
            String test = store.create(t("Проба", "Test")).id();
            clock.set("2026-11-15T08:05:00Z");
            store.create(t("Майстерня", "Workshop"));
            clock.set("2026-11-18T19:40:00Z");
            store.create(t("Дача", "Country house"));
            clock.set("2026-11-24T11:10:00Z");
            store.create(t("Гараж", "Garage"));
            clock.set("2026-11-26T20:15:00Z");
            demoName = t("Квартира: вводний щит", "Apartment: main panel");
            StoredPanel created = store.create(demoName);
            demoPanelId = created.id();
            demo = DemoPanel.of(created.panel().content(), locale);
            clock.set("2026-11-29T18:42:00Z");
            store.saveContent(demoPanelId, demo.content());
            clock.set("2026-11-30T07:30:00Z");
            store.moveToTrash(old);
            clock.set("2026-11-30T07:31:00Z");
            store.moveToTrash(test);
        }
        Files.writeString(dataDir.resolve(UUID.randomUUID() + ".json"),
                "{\"formatVersion\": 2, \"id\": \"x\"}", StandardCharsets.UTF_8);
        Files.writeString(dataDir.resolve(UUID.randomUUID() + ".json"), "{ not json", StandardCharsets.UTF_8);
    }

    // ---- helpers ----

    private static void await(BooleanSupplier condition) throws TimeoutException {
        WaitForAsyncUtils.waitFor(20, TimeUnit.SECONDS, condition::getAsBoolean);
    }

    private static boolean present(FxRobot robot, String query) {
        return robot.lookup(query).tryQuery().isPresent();
    }

    private static void pause(long millis) {
        WaitForAsyncUtils.waitForFxEvents();
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        WaitForAsyncUtils.waitForFxEvents();
    }

    private static Object read(Object target, String name) {
        try {
            Class<?> type = target.getClass();
            while (type != null) {
                try {
                    Field field = type.getDeclaredField(name);
                    field.setAccessible(true);
                    return field.get(target);
                } catch (NoSuchFieldException e) {
                    type = type.getSuperclass();
                }
            }
            throw new IllegalStateException("No field " + name);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private EditorScreen editor() {
        return (EditorScreen) read(stage.getScene().getRoot(), "screen");
    }

    private EditorModel model() {
        return (EditorModel) read(editor(), "model");
    }

    private SchematicView view() {
        return (SchematicView) read(editor(), "view");
    }

    private Node find(FxRobot robot, String query) {
        return robot.lookup(query).queryAs(Node.class);
    }

    private void fx(FxRobot robot, Runnable action) {
        robot.interact(action);
    }

    private Window dialog(FxRobot robot) throws TimeoutException {
        await(() -> robot.listWindows().stream().anyMatch(w -> w.isShowing() && w != stage
                && w.getScene() != null && w.getScene().getRoot() instanceof DialogPane));
        pause(400);
        return robot.listWindows().stream().filter(w -> w.isShowing() && w != stage && w.getScene() != null
                && w.getScene().getRoot() instanceof DialogPane).findFirst().orElseThrow();
    }

    private void closeDialog(FxRobot robot, Window window) {
        fx(robot, window::hide);
        pause(200);
    }

    private void save(BufferedImage image, String name) throws IOException {
        long size = Shots.write(image, outDir.resolve(name + ".png"));
        written.add(String.format("%s/%s.png %d KB (%dx%d)", locale.getLanguage(), name, (size + 1023) / 1024,
                image.getWidth(), image.getHeight()));
    }

    private BufferedImage window() {
        return Shots.snapshot(stage.getScene().getRoot(), 1);
    }

    private BufferedImage crop(BufferedImage window, Shots.Area area) {
        return Shots.crop(window, 1, area);
    }

    // ---- the run ----

    void generate(FxRobot robot) throws Exception {
        await(() -> present(robot, "#menuBar") && !Menus.disabled(robot, "menuFileNew"));
        pause(600);
        listShots(robot);
        openDemo(robot);
        overviewShots(robot);
        formShots(robot);
        canvasShots(robot);
        wireShots(robot);
        dialogShots(robot);
        lowerShots(robot);
        headerShots(robot);
        violationShot(robot);
        darkShots(robot);
        written.forEach(System.out::println);
    }

    private void listShots(FxRobot robot) throws Exception {
        save(window(), "panel-list");
        fileMenuShot(robot);
        Menus.fire(robot, "menuFileNew");
        Window create = dialog(robot);
        fx(robot, () -> ((TextField) robot.lookup("#nameField").query())
                .setText(t("Гараж 2", "Garage 2")));
        pause(200);
        save(Shots.snapshot(create.getScene().getRoot(), 1), "create-dialog");
        closeDialog(robot, create);

        Menus.fire(robot, "menuFileTrash");
        await(() -> present(robot, "#deleteForeverButton") && present(robot, "#emptyTrashButton"));
        pause(400);
        save(window(), "trash");
        Menus.fire(robot, "menuFilePanels");
        await(() -> present(robot, "#panelListScreen") && present(robot, "#trashButton"));
        pause(400);
    }

    private void openDemo(FxRobot robot) throws Exception {
        Hyperlink link = robot.lookup(".panel-name").queryAllAs(Hyperlink.class).stream()
                .filter(h -> demoName.equals(h.getText())).findFirst().orElseThrow();
        robot.clickOn(link);
        await(() -> present(robot, "#toggleSummary") && present(robot, "#properties") && model() != null);
        pause(1500);
    }

    private void select(FxRobot robot, ItemRef ref) {
        fx(robot, () -> model().select(ref));
        pause(350);
    }

    private void overviewShots(FxRobot robot) throws Exception {
        fx(robot, () -> model().select(null));
        pause(300);
        BufferedImage window = window();
        save(window, "editor");
        Shots.Area header = Shots.Area.of(find(robot, "#backButton").getParent());
        Shots.Area toolbar = Shots.Area.of(find(robot, "#editorToolbar"));
        Shots.Area canvas = Shots.Area.of(find(robot, "#schematicView"));
        Shots.Area props = Shots.Area.of(find(robot, "#properties"));
        Shots.Area lower = Shots.Area.of(scrollOf(robot, "#shortCircuits"));
        Shots.Area zoom = Shots.Area.of(find(robot, "#zoomFit").getParent());
        Shots.Area trash = Shots.Area.of(find(robot, "#trashButton"));
        Shots.Area dirty = Shots.Area.of(find(robot, "#dirtyLabel"));
        Shots.Area wireBox = Shots.Area.of(find(robot, "#wireSectionBox"));
        Shots.Area addRail = Shots.Area.of(find(robot, "#addRailButton"));
        List<Shots.Callout> markers = List.of(
                new Shots.Callout(1, (trash.x() + trash.width() + dirty.x()) / 2, header.y() + header.height() / 2),
                new Shots.Callout(2, (wireBox.x() + wireBox.width() + addRail.x()) / 2, toolbar.y() + toolbar.height() / 2),
                new Shots.Callout(3, canvas.x() + 24, canvas.y() + 24),
                new Shots.Callout(4, props.x() + props.width() - 22, props.y() + 22),
                new Shots.Callout(5, lower.x() + lower.width() - 36, lower.y() + 22),
                new Shots.Callout(6, zoom.x() - 20, zoom.y() + zoom.height() / 2));
        save(Shots.callouts(window, 1, new Shots.Area(0, 0, WIDTH, HEIGHT), markers), "editor-callouts");

        // the toolbar and the header, twice the size, with numbered controls
        BufferedImage big = Shots.snapshot(stage.getScene().getRoot(), 2);
        Shots.Area band = new Shots.Area(0, toolbar.y() - 4, WIDTH, toolbar.height() + 26);
        List<Shots.Callout> controls = new ArrayList<>();
        String[] ids = {"#undoButton", "#redoButton", "#deleteSelectedButton", "#wireColourBox", "#wireSectionBox",
                "#addRailButton", "#addInputCableButton", "#addOutputCableButton", "#addElementButton",
                "#translucentToggle", "#fullscreenToggle"};
        for (int i = 0; i < ids.length; i++) {
            Shots.Area a = Shots.Area.of(find(robot, ids[i]));
            controls.add(new Shots.Callout(i + 1, a.x() + a.width() / 2, toolbar.y() + toolbar.height() + 8));
        }
        BufferedImage bar = Shots.crop(big, 2, band);
        save(Shots.callouts(bar, 2, band, controls), "toolbar");
    }

    private Node scrollOf(FxRobot robot, String insideQuery) {
        Node node = find(robot, insideQuery);
        while (node != null && !(node instanceof ScrollPane)) {
            node = node.getParent();
        }
        return node;
    }

    private void formShots(FxRobot robot) throws Exception {
        Shots.Area propsArea;
        fx(robot, () -> model().select(null));
        pause(300);
        propsArea = Shots.Area.of(find(robot, "#properties"));
        save(propsShot(propsArea), "props-panel");
        DemoPanel.Ids id = demo.ids;
        form(robot, new ItemRef(ItemRef.Kind.RAIL, id.rail2()), "props-rail");
        form(robot, new ItemRef(ItemRef.Kind.ELEMENT, id.relay()), "props-device");
        form(robot, new ItemRef(ItemRef.Kind.ELEMENT, id.ats()), "props-ats");
        form(robot, new ItemRef(ItemRef.Kind.ELEMENT, id.spd()), "props-accessory");
        form(robot, new ItemRef(ItemRef.Kind.BLOCK, id.rowBlock()), "props-block-row");
        form(robot, new ItemRef(ItemRef.Kind.BLOCK, id.railBlock()), "props-block-rail");
        form(robot, new ItemRef(ItemRef.Kind.BUSBAR, id.busbar()), "props-busbar");
        form(robot, new ItemRef(ItemRef.Kind.INPUT_CABLE, id.mains()), "props-cable-input");
        form(robot, new ItemRef(ItemRef.Kind.OUTPUT_CABLE, id.kitchen()), "props-cable-output");
        form(robot, new ItemRef(ItemRef.Kind.WIRE, id.wireSelected()), "props-wire");
        // the selected wire on the canvas, bend handles visible
        BufferedImage window = window();
        save(crop(window, Shots.Area.of(find(robot, "#schematicView"))), "wire-selected");
        fx(robot, () -> model().select(null));
    }

    private BufferedImage propsShot(Shots.Area area) {
        return crop(window(), area);
    }

    private void form(FxRobot robot, ItemRef ref, String name) throws IOException {
        select(robot, ref);
        save(propsShot(Shots.Area.of(find(robot, "#properties"))), name);
    }

    private void canvasShots(FxRobot robot) throws Exception {
        SchematicView view = view();
        DemoPanel.Ids id = demo.ids;
        Shots.Area canvas = Shots.Area.of(find(robot, "#schematicView"));
        // devices and the busbar of rail 2
        zoomOn(robot, new ItemRef(ItemRef.Kind.BUSBAR, id.busbar()), 0.42);
        save(crop(window(), middle(robot)), "canvas-busbar");
        zoomOn(robot, new ItemRef(ItemRef.Kind.ELEMENT, id.ats()), 0.4);
        save(crop(window(), middle(robot)), "canvas-ats");
        zoomOn(robot, new ItemRef(ItemRef.Kind.INPUT_CABLE, id.mains()), 0.4);
        save(crop(window(), middle(robot)), "canvas-cables");
        zoomOn(robot, new ItemRef(ItemRef.Kind.ELEMENT, id.socket()), 0.4);
        save(crop(window(), middle(robot)), "canvas-accessories");
        fx(robot, view::fit);
        pause(500);
        // translucent mode
        fx(robot, () -> model().translucentProperty().set(true));
        pause(500);
        save(crop(window(), canvas), "canvas-translucent");
        fx(robot, () -> model().translucentProperty().set(false));
        pause(300);
    }

    /** Zooms the canvas on an item (factor below 1 zooms in) and puts the item in the middle of the view. */
    private void zoomOn(FxRobot robot, ItemRef ref, double factor) {
        fx(robot, () -> {
            SchematicView view = view();
            view.fit();
            double[] centre = itemCentre(ref);
            view.zoomAt(centre[0], centre[1], factor);
        });
        pause(300);
        fx(robot, () -> {
            SchematicView view = view();
            double[] centre = itemCentre(ref);
            view.panTo(view.panX() + view.getWidth() / 2 - centre[0], view.panY() + view.getHeight() / 2 - centre[1]);
        });
        pause(500);
    }

    /** The canvas, narrowed to its middle (the zoomed picture is centred there). */
    private Shots.Area middle(FxRobot robot) {
        Shots.Area canvas = Shots.Area.of(find(robot, "#schematicView"));
        double width = Math.min(canvas.width(), 840);
        return new Shots.Area(canvas.x() + (canvas.width() - width) / 2, canvas.y(), width, canvas.height());
    }

    /** The centre of an item in the local coordinates of the schematic view (found through its hit node). */
    private double[] itemCentre(ItemRef ref) {
        SchematicView view = view();
        for (Node node : view.lookupAll("*")) {
            Object data = node.getUserData();
            if (data instanceof Target.Item item && item.ref().equals(ref)) {
                var b = view.sceneToLocal(node.localToScene(node.getBoundsInLocal()));
                return new double[] {b.getMinX() + b.getWidth() / 2, b.getMinY() + b.getHeight() / 2};
            }
        }
        return new double[] {view.getWidth() / 2, view.getHeight() / 2};
    }

    private void wireShots(FxRobot robot) throws Exception {
        SchematicView view = view();
        Shots.Area canvas = Shots.Area.of(find(robot, "#schematicView"));
        DemoPanel.Ids id = demo.ids;
        // a wire in progress: from the free output of the contactor, with one bend, the pointer towards the N bar
        Endpoint start = new Endpoint.PoleTerminal(id.contactor(), 1, PoleSide.OUTPUT);
        fx(robot, () -> {
            PanelContent content = model().content();
            var layout = view.drawingLayout();
            Pt from = Terminals.endpointPoint(layout, start).orElseThrow();
            Pt bend = new Pt(from.x(), from.y() + 350);
            model().drawingProperty().set(new EditorModel.WireDrawing(start, List.of(bend),
                    WireColour.BLUE, content));
            view.refreshDrawingVisuals(new Pt(bend.x() + 900, bend.y()));
        });
        pause(500);
        save(crop(window(), canvas), "wire-drawing");
        fx(robot, () -> model().cancelDrawing());
        pause(200);

        // a short circuit: the two inputs of source B of the ATS are joined
        fx(robot, () -> model().run(demo.shortCircuit(), "editor.history.addWire"));
        await(() -> !model().analysisProperty().get().shortCircuits().isEmpty());
        pause(800);
        fx(robot, () -> model().focusGroup(model().analysisProperty().get().shortCircuits().get(0).wireIds()));
        pause(500);
        save(window(), "short-circuit");
        save(crop(window(), Shots.Area.of(scrollOf(robot, "#shortCircuits"))), "short-circuit-list");
        zoomOn(robot, new ItemRef(ItemRef.Kind.ELEMENT, id.ats()), 0.4);
        fx(robot, () -> model().focusGroup(model().analysisProperty().get().shortCircuits().get(0).wireIds()));
        pause(500);
        save(crop(window(), middle(robot)), "short-circuit-canvas");
        fx(robot, view::fit);
        fx(robot, () -> model().undo());
        await(() -> model().analysisProperty().get().shortCircuits().isEmpty());
        pause(500);
        fx(robot, () -> model().select(null));
    }

    private void dialogShots(FxRobot robot) throws Exception {
        fx(robot, () -> model().select(new ItemRef(ItemRef.Kind.RAIL, demo.ids.rail2())));
        pause(300);
        robot.clickOn("#addElementButton");
        Window add = dialog(robot);
        fx(robot, () -> {
            Stage st = (Stage) add;
            st.setResizable(true);
            st.setHeight(1020);
        });
        pause(500);
        save(Shots.snapshot(add.getScene().getRoot(), 1), "add-element");
        robot.clickOn("#phaseMode3");
        pause(500);
        save(Shots.snapshot(add.getScene().getRoot(), 1), "add-element-3p");
        robot.clickOn("#phaseMode1");
        pause(300);
        closeDialog(robot, add);

        robot.clickOn("#exportPdfButton");
        Window export = dialog(robot);
        save(Shots.snapshot(export.getScene().getRoot(), 1), "export-dialog");
        closeDialog(robot, export);

        // the appearance submenu of Settings with its pop-ups
        Menu settings = (Menu) Menus.item(robot, "menuSettings");
        Menu appearance = (Menu) Menus.item(robot, "menuSettingsAppearance");
        fx(robot, settings::show);
        pause(400);
        // the submenu opens when its entry is hovered
        String entry = appearance.getText().replace("_", "");
        Node item = robot.lookup(".menu-item").queryAllAs(Node.class).stream()
                .filter(n -> n.lookupAll(".label").stream().anyMatch(l -> l instanceof javafx.scene.control.Labeled lab
                        && entry.equals(String.valueOf(lab.getText()).replace("_", ""))))
                .findFirst().orElseThrow();
        robot.moveTo(item);
        pause(1500);
        save(menuCrop(robot, new Shots.Area(0, 0, 640, 380)), "appearance-menu");
        fx(robot, appearance::hide);
        fx(robot, settings::hide);
        pause(300);
    }

    /** The open File menu on the panel list (a docs screenshot of the menu). */
    private void fileMenuShot(FxRobot robot) throws Exception {
        Menu file = (Menu) Menus.item(robot, "menuFile");
        fx(robot, file::show);
        pause(500);
        save(menuCrop(robot, new Shots.Area(0, 0, 520, 330)), "file-menu");
        fx(robot, file::hide);
        pause(300);
    }

    /** The main window with every open pop-up window drawn on it, cropped to {@code area}. */
    private BufferedImage menuCrop(FxRobot robot, Shots.Area area) {
        BufferedImage base = window();
        BufferedImage composed = new BufferedImage(base.getWidth(), base.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = composed.createGraphics();
        g.drawImage(base, 0, 0, null);
        for (Window w : robot.listWindows()) {
            if (w.isShowing() && w != stage && w.getScene() != null) {
                // the sub-menu pop-ups have a transparent fill of their own: draw them on white with a thin border
                BufferedImage part = Shots.snapshot(w.getScene().getRoot(), 1, javafx.scene.paint.Color.WHITE);
                int x = (int) (w.getX() - stage.getX());
                int y = (int) (w.getY() - stage.getY());
                g.drawImage(part, x, y, null);
                g.setColor(new java.awt.Color(0xC4CAD3));
                g.drawRect(x, y, part.getWidth() - 1, part.getHeight() - 1);
            }
        }
        g.dispose();
        return Shots.crop(composed, 1, area);
    }

    private void lowerShots(FxRobot robot) throws Exception {
        robot.clickOn("#toggleSummary");
        pause(500);
        ScrollPane scroll = (ScrollPane) scrollOf(robot, "#toggleSummary");
        fx(robot, () -> {
            scroll.setPrefHeight(560);
            scroll.setMaxHeight(560);
        });
        pause(600);
        save(window(), "summary");
        fx(robot, () -> {
            scroll.setPrefHeight(190);
            scroll.setMaxHeight(190);
        });
        robot.clickOn("#toggleSummary");
        pause(300);
    }

    private void headerShots(FxRobot robot) throws Exception {
        Node row = find(robot, "#backButton").getParent();
        robot.clickOn("#renameButton");
        await(() -> present(robot, "#renameField"));
        pause(400);
        Shots.Area area = Shots.Area.of(row).grow(6);
        save(crop(window(), new Shots.Area(0, Math.max(0, area.y()), 1100, area.height())), "rename-header");
        robot.clickOn("#renameCancel");
        pause(300);
        // saving: make an edit, save, show the notice
        fx(robot, () -> model().run(RailCommands.setRailSpacing(demo.ids.rail2(), 1850),
                "editor.history.changeRailSpacing"));
        pause(500);
        save(crop(window(), Shots.Area.of(row).grow(6)), "header-unsaved");
        fx(robot, () -> model().undo());
        pause(300);
    }

    private void violationShot(FxRobot robot) throws Exception {
        // a stored panel that fails validation (two devices overlap): it opens with the violations highlighted
        robot.clickOn("#backButton");
        await(() -> present(robot, "#panelListScreen"));
        PanelContent good = demo.content();
        List<Rail> rails = new ArrayList<>(good.rails());
        Rail rail2 = rails.get(1);
        List<Element> elements = new ArrayList<>(rail2.elements());
        Device second = (Device) elements.get(1);
        elements.set(1, new Device(second.id(), 0, second.widthModules(), second.label(),
                second.marking(), second.sidesSwapped(), second.style(), second.on(), second.poles()));
        rails.set(1, new Rail(rail2.id(), rail2.spacingTenths(), elements, rail2.terminalBlocks(), rail2.busbars()));
        PanelContent broken = new PanelContent(good.railWidthModules(), good.inputCableSide(), good.outputCableSide(),
                good.inputCables(), good.outputCables(), good.terminalRow(), good.bottomTerminalRow(), rails,
                List.of());
        String name = t("Щит із помилками", "Panel with errors");
        String id = UUID.randomUUID().toString();
        StoredPanel stored = new StoredPanel(new Panel(id, name, broken),
                PanelMetadata.created(Instant.parse("2026-11-27T10:00:00Z")));
        Path file = dataDir.resolve(id + ".json");
        Files.writeString(file, PanelCodec.write(stored), StandardCharsets.UTF_8);
        Menus.fire(robot, "menuFileTrash");
        await(() -> present(robot, "#deleteForeverButton"));
        Menus.fire(robot, "menuFilePanels");
        await(() -> robot.lookup(".panel-name").queryAllAs(Hyperlink.class).stream()
                .anyMatch(h -> name.equals(h.getText())));
        pause(300);
        Hyperlink link = robot.lookup(".panel-name").queryAllAs(Hyperlink.class).stream()
                .filter(h -> name.equals(h.getText())).findFirst().orElseThrow();
        robot.clickOn(link);
        await(() -> present(robot, "#violations"));
        pause(1200);
        save(window(), "violations");
        // the broken panel is only for this shot: remove it so it does not appear in the later list shots
        Files.delete(file);
        robot.clickOn("#backButton");
        pause(300);
    }

    private void darkShots(FxRobot robot) throws Exception {
        await(() -> present(robot, "#menuBar"));
        fx(robot, () -> Menus.item(robot, "mode-dark").fire());
        pause(600);
        openDemoAgain(robot);
        fx(robot, () -> model().select(new ItemRef(ItemRef.Kind.ELEMENT, demo.ids.relay())));
        pause(500);
        save(window(), "editor-dark");
        robot.clickOn("#backButton");
        await(() -> present(robot, "#panelListScreen"));
        pause(500);
        save(window(), "panel-list-dark");
    }

    private void openDemoAgain(FxRobot robot) throws Exception {
        await(() -> robot.lookup(".panel-name").queryAllAs(Hyperlink.class).stream()
                .anyMatch(h -> demoName.equals(h.getText())));
        openDemo(robot);
    }

}
