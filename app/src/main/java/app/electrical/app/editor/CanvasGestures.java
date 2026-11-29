package app.electrical.app.editor;

import app.electrical.app.i18n.Messages;
import app.electrical.core.editor.BlockCommands;
import app.electrical.core.editor.BusbarCommands;
import app.electrical.core.editor.Busbars;
import app.electrical.core.editor.Command;
import app.electrical.core.editor.CommandResult;
import app.electrical.core.editor.ContentIndex;
import app.electrical.core.editor.ElementCommands;
import app.electrical.core.editor.ItemRef;
import app.electrical.core.editor.Placement;
import app.electrical.core.editor.Rejection;
import app.electrical.core.editor.Routes;
import app.electrical.core.editor.WireCommands;
import app.electrical.core.editor.WireDefaults;
import app.electrical.core.geometry.BlockBox;
import app.electrical.core.geometry.Direction;
import app.electrical.core.geometry.ElementBox;
import app.electrical.core.geometry.Geometry;
import app.electrical.core.geometry.Layout;
import app.electrical.core.geometry.Pt;
import app.electrical.core.geometry.SchematicArt;
import app.electrical.core.geometry.Terminals;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarCoverage;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.Limits;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.RailItem;
import app.electrical.core.model.Row;
import app.electrical.core.model.Wire;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;

/**
 * The mouse handling of the canvas (the web {@code PanelCanvas}): selection, dragging and copying items, the busbar
 * edge, wire drawing, bend editing, panning and zooming. Gestures preview with the pure
 * {@link Command#apply} on the committed content and apply one command when the mouse is released, so a whole drag is
 * one undo step.
 */
final class CanvasGestures {

    private static final double DRAG_THRESHOLD = 4;
    private static final double WHEEL_SPEED = 0.0035;
    private static final long FINISH_DEBOUNCE_MS = 500;
    private static final int SNAP = 10;
    private static final int MIN_BUSBAR = 2;

    private enum Type { PAN, ITEM, BEND, EDGE }

    /** Where an item is dropped: a rail (railId set) or a terminal row, at a module offset. */
    private record Drop(String railId, int railIndex, Row row, int offset) {
        boolean inRow() {
            return railId == null;
        }
    }

    private static final class Gesture {
        Type type;
        double startX;
        double startY;
        double panX;
        double panY;
        boolean bendOnClick;
        boolean moved;
        // item
        String id;
        boolean block;
        boolean row;
        boolean toggle;
        String copyId;
        double grabDx;
        boolean copy;
        Drop target;
        String error;
        Pt lastPoint;
        // bend
        String wireId;
        int bendIndex;
        Pt to;
        // busbar edge
        int count;
        boolean hasPreview;
        /** Counts the previews asked for; a drawing that arrives for an older one is dropped. */
        int previewSeq;
    }

    private final SchematicView view;
    private final EditorModel model;
    private final Messages messages;
    private Gesture gesture;
    private String lastFinishKey = "";
    private long lastFinishTime;

    CanvasGestures(SchematicView view, EditorModel model) {
        this.view = view;
        this.model = model;
        this.messages = model.messages();
        view.addEventHandler(MouseEvent.MOUSE_PRESSED, this::pressed);
        view.addEventHandler(MouseEvent.MOUSE_DRAGGED, this::dragged);
        view.addEventHandler(MouseEvent.MOUSE_RELEASED, this::released);
        view.addEventHandler(MouseEvent.MOUSE_MOVED, this::moved);
        view.addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
            view.hover(null, 0, 0);
            view.hideTooltip();
        });
        view.addEventHandler(ScrollEvent.SCROLL, this::scrolled);
    }

    private Layout layout() {
        return view.committed().drawing().layout();
    }

    private PanelContent content() {
        return view.committed().content();
    }

    private Pt units(MouseEvent e) {
        return view.toUnits(e.getSceneX(), e.getSceneY());
    }

    private static int snap10(int v) {
        return Math.round(v / (float) SNAP) * SNAP;
    }

    // ---- press ----

    private void pressed(MouseEvent e) {
        if (e.getButton() != MouseButton.PRIMARY) {
            return;
        }
        // a pending property edit commits when the focus leaves its field, before the selection changes
        view.requestFocus();
        view.hideTooltip();
        Target target = view.targetOf(e);
        Pt u = units(e);
        if (isSecondClick(e) && doubleClicked(target, u)) {
            gesture = null;
            return;
        }
        if (model.drawingProperty().get() != null && !(target instanceof Target.Terminal)
                && !(target instanceof Target.Background)) {
            addDrawnBend(u);
            return;
        }
        switch (target) {
            case Target.Terminal terminal -> onTerminal(terminal, e);
            case Target.Toggle toggle -> startItem(new ItemRef(ItemRef.Kind.ELEMENT, toggle.elementId()), true, e, u);
            case Target.Item item -> {
                switch (item.ref().kind()) {
                    case ELEMENT, BLOCK -> startItem(item.ref(), false, e, u);
                    default -> model.select(item.ref());
                }
            }
            case Target.BusbarEdge edge -> {
                if (model.readOnly() || model.translucentProperty().get()) {
                    return;
                }
                Gesture g = new Gesture();
                g.type = Type.EDGE;
                g.id = edge.busbarId();
                g.count = content().rails().stream().flatMap(r -> r.busbars().stream())
                        .filter(b -> b.id().equals(edge.busbarId())).mapToInt(b -> b.count()).findFirst().orElse(0);
                gesture = g;
            }
            case Target.Bend bend -> {
                if (model.readOnly()) {
                    return;
                }
                Gesture g = new Gesture();
                g.type = Type.BEND;
                g.wireId = bend.wireId();
                g.bendIndex = bend.index();
                gesture = g;
            }
            case Target.Background background -> {
                if (model.drawingProperty().get() == null) {
                    model.select(null);
                }
                Gesture g = new Gesture();
                g.type = Type.PAN;
                g.startX = e.getSceneX();
                g.startY = e.getSceneY();
                g.panX = view.panX();
                g.panY = view.panY();
                g.bendOnClick = model.drawingProperty().get() != null;
                gesture = g;
            }
        }
    }

    private void startItem(ItemRef ref, boolean toggle, MouseEvent e, Pt u) {
        model.select(ref);
        if (model.readOnly()) {
            return;
        }
        boolean block = ref.kind() == ItemRef.Kind.BLOCK;
        int x;
        boolean row;
        if (block) {
            BlockBox box = layout().blocks().get(ref.id());
            if (box == null) {
                return;
            }
            x = box.x();
            row = !box.onRail();
        } else {
            ElementBox box = layout().elements().get(ref.id());
            if (box == null) {
                return;
            }
            x = box.x();
            row = false;
        }
        Gesture g = new Gesture();
        g.type = Type.ITEM;
        g.id = ref.id();
        g.block = block;
        g.row = row;
        g.toggle = toggle;
        g.copyId = model.newId();
        g.grabDx = u.x() - x;
        g.startX = e.getSceneX();
        g.startY = e.getSceneY();
        gesture = g;
    }

    // ---- wire drawing ----

    private void onTerminal(Target.Terminal terminal, MouseEvent e) {
        if (model.readOnly()) {
            return;
        }
        Endpoint ep = terminal.endpoint();
        EditorModel.WireDrawing drawing = model.drawingProperty().get();
        PanelContent c = content();
        if (drawing == null) {
            if (e.getClickCount() >= 2) {
                return;
            }
            if (lastFinishKey.equals(ep.nodeKey()) && System.currentTimeMillis() - lastFinishTime < FINISH_DEBOUNCE_MS) {
                return;
            }
            if (c.wires().size() >= Limits.MAX_WIRES) {
                model.say(EditorTexts.rejection(messages, Rejection.LIMIT, "wires"), true);
                return;
            }
            model.drawingProperty().set(new EditorModel.WireDrawing(ep, List.of(),
                    WireDefaults.defaultWireColour(c, ep, model.wireColourProperty().get()), c));
            view.refreshDrawingVisuals(null);
            return;
        }
        // either side of the same contact cancels the drawing
        if (ep.nodeKey().equals(drawing.start().nodeKey())) {
            model.cancelDrawing();
            return;
        }
        Layout l = layout();
        Optional<Pt> startPt = Terminals.endpointPoint(l, drawing.start());
        Optional<Pt> endPt = Terminals.endpointPoint(l, ep);
        if (startPt.isEmpty() || endPt.isEmpty()) {
            return;
        }
        List<Pt> bends = Routes.finishDrawnRoute(startPt.get(), drawing.bends(), endPt.get(),
                Terminals.endpointDirection(l, ep).orElse(Direction.UP));
        int total = c.wires().stream().mapToInt(w -> w.bends().size()).sum() + bends.size();
        if (bends.size() > Limits.MAX_BENDS_PER_WIRE || total > Limits.MAX_TOTAL_BENDS) {
            model.say(messages.get("editor.canvas.tooManyBends"), true);
            return;
        }
        String id = model.newId();
        CommandResult outcome = model.run(WireCommands.addWire(new WireCommands.NewWire(id, drawing.start(), ep,
                drawing.colour(), model.wireCrossSectionProperty().get(), bends)), "editor.history.addWire");
        // a rejected wire keeps the drawing so the user can fix the route
        if (!outcome.ok()) {
            return;
        }
        model.select(new ItemRef(ItemRef.Kind.WIRE, id));
        lastFinishKey = ep.nodeKey();
        lastFinishTime = System.currentTimeMillis();
        model.cancelDrawing();
    }

    private void addDrawnBend(Pt u) {
        EditorModel.WireDrawing d = model.drawingProperty().get();
        if (d == null) {
            return;
        }
        if (d.bends().size() >= Limits.MAX_BENDS_PER_WIRE) {
            model.say(messages.get("editor.canvas.bendLimit", "max", Limits.MAX_BENDS_PER_WIRE), true);
            return;
        }
        Optional<Pt> start = Terminals.endpointPoint(layout(), d.start());
        if (start.isEmpty()) {
            return;
        }
        Pt last = d.bends().isEmpty() ? start.get() : d.bends().get(d.bends().size() - 1);
        Pt p = Routes.snapToAxis(last, u);
        if (p.equals(last)) {
            return;
        }
        List<Pt> next = new ArrayList<>(d.bends());
        next.add(p);
        model.drawingProperty().set(new EditorModel.WireDrawing(d.start(), next, d.colour(), d.startedOn()));
    }

    // ---- move ----

    private void moved(MouseEvent e) {
        if (gesture != null) {
            return;
        }
        view.hover(view.targetOf(e), e.getScreenX(), e.getScreenY());
        if (model.drawingProperty().get() != null) {
            view.refreshDrawingVisuals(units(e));
        }
    }

    private void dragged(MouseEvent e) {
        Pt u = units(e);
        if (model.drawingProperty().get() != null) {
            view.refreshDrawingVisuals(u);
        }
        Gesture g = gesture;
        if (g == null) {
            return;
        }
        switch (g.type) {
            case PAN -> {
                double dx = e.getSceneX() - g.startX;
                double dy = e.getSceneY() - g.startY;
                if (!g.moved && Math.hypot(dx, dy) < DRAG_THRESHOLD) {
                    return;
                }
                g.moved = true;
                view.cacheDuringGesture();
                view.panTo(g.panX + dx, g.panY + dy);
            }
            case BEND -> dragBend(g, u);
            case EDGE -> dragEdge(g, u);
            case ITEM -> {
                if (!g.moved && Math.hypot(e.getSceneX() - g.startX, e.getSceneY() - g.startY) < DRAG_THRESHOLD) {
                    return;
                }
                if (model.translucentProperty().get()) {
                    // items cannot be moved or copied in translucent mode; the gesture only stops being a click
                    g.moved = true;
                    return;
                }
                g.lastPoint = u;
                dragItem(g, u, e.isControlDown() || e.isMetaDown());
            }
        }
    }

    private void dragBend(Gesture g, Pt u) {
        g.moved = true;
        g.to = new Pt(snap10(u.x()), snap10(u.y()));
        CommandResult result = model.preview(WireCommands.moveBend(g.wireId, g.bendIndex, g.to));
        view.beginGesture();
        if (result instanceof CommandResult.Applied applied) {
            // a bend never moves the layout: only the dragged wire is drawn again
            boolean shortCircuit = model.analysisProperty().get().shortCircuitWires().contains(g.wireId);
            for (Wire wire : applied.content().wires()) {
                if (wire.id().equals(g.wireId)) {
                    SchematicArt.wirePart(layout(), wire, shortCircuit)
                            .ifPresent(part -> view.previewWire(part, applied.content()));
                    view.moveBendHandles(wire.bends().stream().map(b -> new Pt(b.x(), b.y())).toList());
                }
            }
        }
    }

    /** The covered count nearest to the pointer, within 2..the adjacent free devices; previews it. */
    private void dragEdge(Gesture g, Pt u) {
        PanelContent c = content();
        Optional<ContentIndex.OnRail<Busbar>> found = ContentIndex.of(c).busbar(g.id);
        if (found.isEmpty()) {
            return;
        }
        var rail = found.get().rail();
        var busbar = found.get().item();
        int max = Busbars.maxCount(rail, busbar.firstElementId(), g.id);
        List<RailItem> items = BusbarCoverage.railItems(rail);
        int a = -1;
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id().equals(busbar.firstElementId())) {
                a = i;
            }
        }
        int count = MIN_BUSBAR;
        double best = Double.MAX_VALUE;
        Layout l = layout();
        for (int k = MIN_BUSBAR; k <= max && a >= 0 && a + k - 1 < items.size(); k++) {
            String lastId = items.get(a + k - 1).id();
            int right;
            ElementBox element = l.elements().get(lastId);
            BlockBox block = l.blocks().get(lastId);
            if (element != null) {
                right = element.x() + element.w();
            } else if (block != null) {
                right = block.x() + block.w();
            } else {
                break;
            }
            double d = Math.abs(right - u.x());
            if (d < best) {
                best = d;
                count = k;
            }
        }
        if (g.moved && count == g.count) {
            return;
        }
        g.moved = true;
        g.count = count;
        CommandResult result = model.preview(BusbarCommands.updateBusbar(g.id,
                BusbarCommands.BusbarPatch.none().withCount(count)));
        view.beginGesture();
        if (result instanceof CommandResult.Applied applied && !applied.content().equals(c)) {
            g.hasPreview = true;
            previewLater(g, applied.content());
        } else {
            g.hasPreview = false;
            g.previewSeq++;
            view.showCommitted();
        }
    }

    private void dragItem(Gesture g, Pt u, boolean copy) {
        PanelContent c = content();
        Layout l = layout();
        int x;
        int w;
        int h;
        if (g.block) {
            BlockBox b = l.blocks().get(g.id);
            if (b == null) {
                return;
            }
            x = b.x();
            w = b.w();
            h = b.h();
        } else {
            ElementBox b = l.elements().get(g.id);
            if (b == null) {
                return;
            }
            x = b.x();
            w = b.w();
            h = b.h();
        }
        int offset = Placement.snapOffset(l, (int) Math.round(u.x() - g.grabDx));
        Optional<Row> band = Placement.inRowBand(l, u.y());
        OptionalInt railIndex = g.row && band.isPresent() ? OptionalInt.empty() : Placement.railAtY(l, u.y());
        Drop target = railIndex.isPresent()
                ? new Drop(c.rails().get(railIndex.getAsInt()).id(), railIndex.getAsInt(), null, offset)
                : band.isPresent() ? new Drop(null, -1, band.get(), offset) : null;
        if (g.moved && g.copy == copy && Objects.equals(g.target, target)) {
            return;
        }
        view.beginGesture();
        g.moved = true;
        g.copy = copy;
        int widthModules = w / Geometry.MODULE;
        boolean wrongZone = target != null && target.inRow() != g.row;
        if (target == null || wrongZone) {
            g.target = null;
            g.error = messages.get(target == null
                    ? (g.row ? "editor.canvas.dragToRow" : "editor.canvas.dragToRail")
                    : (g.row ? "editor.canvas.rowBlockToRail" : "editor.canvas.railItemToRow"));
            g.previewSeq++;
            view.showCommitted();
            view.showGhost(u.x() - g.grabDx, u.y() - h / 2.0, w, h, false);
            view.hintProperty().set(g.error);
            return;
        }
        g.target = target;
        CommandResult outcome = model.preview(dropCommand(g, target, copy));
        double gx = l.railsLeft() + (double) offset * Geometry.MODULE;
        double gy = target.inRow() ? (target.row() == Row.TOP ? l.topRowY() : l.bottomRowY())
                : l.rails().get(target.railIndex()).cy() - h / 2.0;
        double gh = target.inRow() ? Geometry.ROW_BLOCK_H : h;
        double gw = (double) widthModules * Geometry.MODULE;
        boolean ok = outcome instanceof CommandResult.Applied;
        g.error = outcome instanceof CommandResult.Rejected r ? EditorTexts.rejection(messages, r) : null;
        if (outcome instanceof CommandResult.Applied applied && !copy && !applied.content().equals(c)) {
            previewLater(g, applied.content());
        } else {
            g.previewSeq++;
            view.showCommitted();
        }
        if (!ok || copy) {
            view.showGhost(gx, gy, gw, gh, ok && copy);
        } else {
            view.hideGhost();
        }
        view.hintProperty().set(g.error);
    }

    /** Draws the preview of a content off the FX thread and shows it when it is still the latest one asked for. */
    private void previewLater(Gesture g, PanelContent content) {
        int seq = ++g.previewSeq;
        model.drawingOfLater(content, drawing -> {
            if (gesture == g && g.previewSeq == seq) {
                view.preview(drawing, content);
            }
        });
    }

    private Command dropCommand(Gesture g, Drop target, boolean copy) {
        if (copy) {
            ElementCommands.CopyTarget into = target.inRow() ? new ElementCommands.CopyTarget.InRow(target.row())
                    : new ElementCommands.CopyTarget.OnRail(target.railId());
            return ElementCommands.copyItem(g.id, g.copyId, into, target.offset());
        }
        if (target.inRow()) {
            return BlockCommands.moveRowBlock(g.id, target.offset(), target.row());
        }
        return ElementCommands.moveItem(g.id, target.railId(), target.offset());
    }

    /** Ctrl / Cmd changed while an item is dragged: the drop is evaluated again (copy or move). */
    void modifierChanged(boolean copy) {
        Gesture g = gesture;
        if (g != null && g.type == Type.ITEM && g.moved && g.lastPoint != null
                && !model.translucentProperty().get()) {
            dragItem(g, g.lastPoint, copy);
        }
    }

    // ---- release ----

    private void released(MouseEvent e) {
        Gesture g = gesture;
        gesture = null;
        if (g == null) {
            return;
        }
        switch (g.type) {
            case PAN -> {
                view.endPan();
                if (g.bendOnClick && !g.moved) {
                    addDrawnBend(units(e));
                }
            }
            case ITEM -> releaseItem(g, e);
            case EDGE -> {
                view.endPreview();
                if (g.moved && g.hasPreview) {
                    model.run(BusbarCommands.updateBusbar(g.id, BusbarCommands.BusbarPatch.none().withCount(g.count)),
                            "editor.history.changeBusbarLength");
                }
            }
            case BEND -> {
                view.endPreview();
                if (g.moved) {
                    model.run(WireCommands.moveBend(g.wireId, g.bendIndex, g.to), "editor.history.moveBend");
                }
            }
        }
    }

    private void releaseItem(Gesture g, MouseEvent e) {
        boolean modifier = e.isControlDown() || e.isMetaDown();
        view.endPreview();
        if (!g.moved) {
            if (g.toggle && !model.readOnly() && !modifier) {
                model.run(ElementCommands.toggleElement(g.id), "editor.history.toggle");
            }
            return;
        }
        if (model.translucentProperty().get()) {
            return;
        }
        // the modifier is read at the drop, not at the start of the drag
        boolean copy = modifier;
        CommandResult check = g.target == null ? null : model.preview(dropCommand(g, g.target, copy));
        if (g.target == null || !(check instanceof CommandResult.Applied)) {
            String reason = g.error != null ? g.error : check instanceof CommandResult.Rejected r
                    ? EditorTexts.rejection(messages, r) : messages.get("editor.canvas.failed");
            model.say(messages.get(copy ? "editor.canvas.notCopied" : "editor.canvas.movedBack", "reason", reason), true);
            return;
        }
        CommandResult outcome = model.run(dropCommand(g, g.target, copy), copy ? "editor.history.copy"
                : g.block ? "editor.history.moveBlock" : "editor.history.moveElement");
        if (outcome.ok() && copy) {
            model.select(new ItemRef(g.block ? ItemRef.Kind.BLOCK : ItemRef.Kind.ELEMENT, g.copyId));
        }
    }

    // ---- double click, wheel ----

    /**
     * The second press of a double click. It is handled on the press, not on MOUSE_CLICKED: JavaFX delivers no click to
     * a pressed node that was removed from the scene before the release, and the hit and handle nodes are rebuilt when
     * the selection changes or a gesture ends.
     */
    private static boolean isSecondClick(MouseEvent e) {
        return e.getClickCount() >= 2 && e.getClickCount() % 2 == 0;
    }

    /** Removes the bend or adds one on the wire under a double click; false when the target is neither. */
    private boolean doubleClicked(Target target, Pt u) {
        if (model.readOnly() || model.drawingProperty().get() != null) {
            return false;
        }
        if (target instanceof Target.Bend bend) {
            model.run(WireCommands.removeBend(bend.wireId(), bend.index()), "editor.history.removeBend");
            return true;
        }
        if (!(target instanceof Target.Item item) || item.ref().kind() != ItemRef.Kind.WIRE) {
            return false;
        }
        Layout l = layout();
        for (Wire wire : content().wires()) {
            if (!wire.id().equals(item.ref().id())) {
                continue;
            }
            Optional<Pt> a = Terminals.endpointPoint(l, wire.start());
            Optional<Pt> b = Terminals.endpointPoint(l, wire.end());
            if (a.isEmpty() || b.isEmpty()) {
                return true;
            }
            int segment = Routes.nearestSegment(new Routes.WirePath(a.get(), b.get(), Routes.bendPoints(wire)), u);
            model.run(WireCommands.insertBend(wire.id(), segment, u), "editor.history.insertBend");
            return true;
        }
        return false;
    }

    private void scrolled(ScrollEvent e) {
        if (e.getDeltaY() == 0) {
            return;
        }
        double factor = Math.exp(-e.getDeltaY() * WHEEL_SPEED);
        var local = view.sceneToLocal(e.getSceneX(), e.getSceneY());
        view.zoomAt(local.getX(), local.getY(), factor);
        e.consume();
    }
}
