package app.electrical.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.Background;
import app.electrical.app.i18n.Messages;
import app.electrical.core.editor.EditorSession;
import app.electrical.core.editor.ItemRef;
import app.electrical.core.editor.WireCommands;
import app.electrical.core.geometry.Pt;
import app.electrical.core.geometry.SchematicPalette;
import app.electrical.core.model.Bend;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.Device;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelMetadata;
import app.electrical.core.model.Pole;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Rail;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import java.time.Instant;
import java.util.List;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Path;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

/** Headless mouse gestures of the schematic canvas: double click on bends and wires, bend drag, selection. */
@ExtendWith(ApplicationExtension.class)
class CanvasGesturesTest {

    private static final String WIRE_ID = "00000000-0000-4000-8000-000000000100";
    private static final String CABLE_WIRE = "00000000-0000-4000-8000-000000000001";
    private static final String DEVICE_ID = "00000000-0000-4000-8000-000000000200";

    private EditorModel model;
    private SchematicView view;

    private static String id(int n) {
        return String.format("00000000-0000-4000-8000-%012d", n);
    }

    /** One input cable (top), one rail with a 2-module breaker; a wire from the cable to the breaker input. */
    private static PanelContent content(List<Bend> bends) {
        InputCable cable = new InputCable(id(900), "", 2300, 5000, 400,
                List.of(new CableWire(CABLE_WIRE, WireColour.BROWN), new CableWire(id(2), WireColour.BLUE)));
        Device breaker = new Device(DEVICE_ID, 6, 2, "", "", false, DeviceStyle.BREAKER, true,
                List.of(new Pole(false), new Pole(false)));
        Device second = new Device(id(201), 8, 1, "", "", false, DeviceStyle.BREAKER, true, List.of(new Pole(false)));
        Device third = new Device(id(202), 9, 1, "", "", false, DeviceStyle.BREAKER, true, List.of(new Pole(false)));
        Busbar busbar = new Busbar(id(300), BusbarType.L, ItemColour.DEFAULT, DEVICE_ID, 2);
        Rail rail = new Rail(id(5001), 1500, List.of(breaker, second, third), List.of(), List.of(busbar));
        Wire wire = new Wire(WIRE_ID, WireColour.BROWN, CrossSection.MM2_2_5, new Endpoint.CableWireRef(CABLE_WIRE),
                new Endpoint.PoleTerminal(DEVICE_ID, 0, PoleSide.INPUT), bends);
        return new PanelContent(60, CableSide.TOP, CableSide.BOTTOM, List.of(cable), List.of(), List.of(), List.of(),
                List.of(rail), List.of(wire));
    }

    @Start
    void start(Stage stage) {
        Messages messages = new Messages();
        // a Z route found by the automatic router
        PanelContent plain = content(List.of());
        EditorSession probe = new EditorSession(plain, false);
        probe.apply(WireCommands.resetRoute(WIRE_ID), "route");
        // plus one collinear bend on the first segment, so removing a bend leaves a valid orthogonal route
        Bend corner = probe.content().wires().get(0).bends().get(0);
        probe.apply(WireCommands.insertBend(WIRE_ID, 0, new Pt(corner.x(), corner.y() - 400)), "bend");
        PanelContent routed = probe.content();
        EditorSession session = new EditorSession(routed, false);
        StoredPanel stored = new StoredPanel(new Panel(id(777), "test", routed), PanelMetadata.created(Instant.now()));
        EditorModel.Analysis analysis = EditorModel.Analysis.of(routed);
        model = new EditorModel(messages, new Background(), stored, session, analysis,
                EditorModel.snapshotOf(messages.texts(), routed, analysis.shortCircuitWires(),
                        SchematicPalette.LIGHT));
        view = new SchematicView(model);
        stage.setScene(new Scene(view, 1100, 700));
        stage.show();
    }

    private List<Wire> wires() {
        return model.session().content().wires();
    }

    private int bendCount() {
        return wires().get(0).bends().size();
    }

    private Node hit(Class<? extends Target> kind) {
        return view.lookupAll("*").stream().filter(n -> kind.isInstance(n.getUserData())).findFirst().orElseThrow();
    }

    /** Screen position of a point in drawing units. */
    private Point2D screen(Pt units) {
        Node anyHit = hit(Target.Background.class);
        return anyHit.localToScreen(units.x(), units.y());
    }

    private Point2D bendScreen(int k) {
        Bend b = wires().get(0).bends().get(k);
        return screen(new Pt(b.x(), b.y()));
    }

    private void settle() {
        WaitForAsyncUtils.waitForFxEvents();
    }

    @Test
    void theFixtureHasBendsToPlay(FxRobot robot) {
        settle();
        assertThat(bendCount()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void doubleClickOnABendOfTheSelectedWireRemovesIt(FxRobot robot) {
        settle();
        robot.interact(() -> model.select(new ItemRef(ItemRef.Kind.WIRE, WIRE_ID)));
        settle();
        int before = bendCount();

        robot.doubleClickOn(bendScreen(0), MouseButton.PRIMARY);
        settle();

        assertThat(bendCount()).isLessThan(before);
        assertThat(model.undoLabelProperty().get()).isEqualTo("editor.history.removeBend");
    }

    @Test
    void doubleClickOnABendOfAnUnselectedWireSelectsThenRemovesIt(FxRobot robot) {
        settle();
        robot.interact(() -> model.select(null));
        settle();
        int before = bendCount();

        // the first click selects the wire (its bend handles appear), the second one lands on the new handle
        robot.doubleClickOn(bendScreen(0), MouseButton.PRIMARY);
        settle();

        assertThat(model.selectionProperty().get()).isEqualTo(new ItemRef(ItemRef.Kind.WIRE, WIRE_ID));
        assertThat(bendCount()).isLessThan(before);
        assertThat(model.undoLabelProperty().get()).isEqualTo("editor.history.removeBend");
    }

    @Test
    void doubleClickOnAWireSegmentInsertsABend(FxRobot robot) {
        settle();
        robot.interact(() -> model.select(new ItemRef(ItemRef.Kind.WIRE, WIRE_ID)));
        settle();
        int before = bendCount();
        Bend b0 = wires().get(0).bends().get(0);
        Bend b1 = wires().get(0).bends().size() > 1 ? wires().get(0).bends().get(1) : null;
        // the middle of the segment between the first two bends (or past the first bend along its segment)
        Pt target = b1 != null ? new Pt((b0.x() + b1.x()) / 2, (b0.y() + b1.y()) / 2)
                : new Pt(b0.x(), b0.y() - 150);
        robot.doubleClickOn(screen(target), MouseButton.PRIMARY);
        settle();

        assertThat(bendCount()).isEqualTo(before + 1);
        assertThat(model.undoLabelProperty().get()).isEqualTo("editor.history.insertBend");
    }

    @Test
    void draggingABendMovesItWithOneUndoStep(FxRobot robot) {
        settle();
        robot.interact(() -> model.select(new ItemRef(ItemRef.Kind.WIRE, WIRE_ID)));
        settle();
        int before = bendCount();
        Bend first = wires().get(0).bends().get(0);

        Point2D from = bendScreen(0);
        robot.drag(from, MouseButton.PRIMARY).moveBy(40, 40).drop();
        settle();

        assertThat(bendCount()).isEqualTo(before);
        assertThat(wires().get(0).bends().get(0)).isNotEqualTo(first);
        assertThat(model.undoLabelProperty().get()).isEqualTo("editor.history.moveBend");
        robot.interact(() -> model.undo());
        settle();
        assertThat(wires().get(0).bends().get(0)).isEqualTo(first);
    }

    @Test
    void aSingleClickOnAWireSelectsIt(FxRobot robot) {
        settle();
        robot.interact(() -> model.select(null));
        settle();
        Bend b = wires().get(0).bends().get(0);

        robot.clickOn(bendScreen(0), MouseButton.PRIMARY);
        settle();

        assertThat(model.selectionProperty().get()).isEqualTo(new ItemRef(ItemRef.Kind.WIRE, WIRE_ID));
        assertThat(bendCount()).isGreaterThanOrEqualTo(1);
        assertThat(b).isNotNull();
    }

    // ---- other gestures ----

    private Point2D terminalScreen(Endpoint endpoint) {
        Pt pt = app.electrical.core.geometry.Terminals.endpointPoint(view.committed().drawing().layout(), endpoint)
                .orElseThrow();
        return screen(pt);
    }

    private Point2D centreOf(Class<? extends Target> kind) {
        Node node = hit(kind);
        var b = node.getBoundsInLocal();
        return node.localToScreen((b.getMinX() + b.getMaxX()) / 2, (b.getMinY() + b.getMaxY()) / 2);
    }

    @Test
    void clickingTheToggleZoneSwitchesTheDevice(FxRobot robot) {
        settle();
        robot.clickOn(centreOf(Target.Toggle.class), MouseButton.PRIMARY);
        settle();

        assertThat(model.undoLabelProperty().get()).isEqualTo("editor.history.toggle");
    }

    @Test
    void aWireIsDrawnByClicksWithAnIntermediateBend(FxRobot robot) {
        settle();
        Endpoint start = new Endpoint.CableWireRef(id(2));
        Endpoint end = new Endpoint.PoleTerminal(id(201), 0, PoleSide.INPUT);
        int wires = wires().size();
        Point2D from = terminalScreen(start);
        Point2D to = terminalScreen(end);

        robot.clickOn(from, MouseButton.PRIMARY);
        settle();
        assertThat(model.drawingProperty().get()).isNotNull();
        // an intermediate bend: a click on the empty sheet below the cable
        robot.clickOn(new Point2D(from.getX(), from.getY() + 60), MouseButton.PRIMARY);
        settle();
        assertThat(model.drawingProperty().get().bends()).hasSize(1);
        robot.clickOn(to, MouseButton.PRIMARY);
        settle();

        assertThat(wires()).hasSize(wires + 1);
        assertThat(model.drawingProperty().get()).isNull();
        assertThat(model.undoLabelProperty().get()).isEqualTo("editor.history.addWire");
    }

    @Test
    void doubleClickingTheEndContactDoesNotStartANewWire(FxRobot robot) {
        settle();
        Endpoint start = new Endpoint.CableWireRef(id(2));
        Endpoint end = new Endpoint.PoleTerminal(id(201), 0, PoleSide.INPUT);
        robot.clickOn(terminalScreen(start), MouseButton.PRIMARY);
        settle();

        robot.doubleClickOn(terminalScreen(end), MouseButton.PRIMARY);
        settle();

        assertThat(wires()).hasSize(2);
        assertThat(model.drawingProperty().get()).isNull();
    }

    @Test
    void draggingTheBusbarEdgeChangesItsLength(FxRobot robot) {
        settle();
        robot.interact(() -> model.select(new ItemRef(ItemRef.Kind.BUSBAR, id(300))));
        settle();
        Point2D handle = centreOf(Target.BusbarEdge.class);

        robot.drag(handle, MouseButton.PRIMARY).moveBy(60, 0).drop();
        settle();

        assertThat(model.undoLabelProperty().get()).isEqualTo("editor.history.changeBusbarLength");
        assertThat(model.session().content().rails().get(0).busbars().get(0).count()).isEqualTo(3);
    }

    @Test
    void droppingADeviceWithCtrlCopiesIt(FxRobot robot) throws InterruptedException {
        settle();
        var box = view.committed().drawing().layout().elements().get(id(202));
        Point2D from = screen(new Pt(box.x() + box.w() / 2, box.y() + box.h() - 60));
        int devices = model.session().content().rails().get(0).elements().size();

        robot.drag(from, MouseButton.PRIMARY).moveBy(300, 0);
        robot.press(KeyCode.CONTROL);
        robot.moveBy(5, 0);
        WaitForAsyncUtils.sleep(300, java.util.concurrent.TimeUnit.MILLISECONDS);
        robot.drop();
        robot.release(KeyCode.CONTROL);
        settle();

        assertThat(model.session().content().rails().get(0).elements()).hasSize(devices + 1);
        assertThat(model.undoLabelProperty().get()).isEqualTo("editor.history.copy");
    }
}
