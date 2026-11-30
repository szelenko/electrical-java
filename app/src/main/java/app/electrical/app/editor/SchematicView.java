package app.electrical.app.editor;

import app.electrical.core.editor.BusbarIssues;
import app.electrical.core.editor.ItemRef;
import app.electrical.core.editor.Routes;
import app.electrical.core.geometry.BlockBox;
import app.electrical.core.geometry.BusbarBox;
import app.electrical.core.geometry.CableBox;
import app.electrical.core.geometry.Colours;
import app.electrical.core.geometry.Drawing;
import app.electrical.core.geometry.ElementBox;
import app.electrical.core.geometry.Layout;
import app.electrical.core.geometry.Part;
import app.electrical.core.geometry.PathCommand;
import app.electrical.core.geometry.Pt;
import app.electrical.core.geometry.RailBox;
import app.electrical.core.geometry.SchematicArt;
import app.electrical.core.geometry.SchematicPalette;
import app.electrical.core.geometry.Styles;
import app.electrical.core.geometry.Terminals;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Wire;
import app.electrical.core.shortcircuit.Energisation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javafx.animation.PauseTransition;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.event.EventHandler;
import javafx.scene.CacheHint;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Path;
import javafx.scene.shape.Polyline;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;
import javafx.util.Duration;

/**
 * The interactive schematic: the core's {@link Drawing} as shape nodes in model units (tenths of a millimetre) under a
 * zoom/pan transform, with invisible hit nodes, selection / hover / violation outlines and the gesture visuals as
 * overlay layers. A new drawing only rebuilds the parts that changed; selection and hover only touch the outline
 * layers. The mouse handling is in {@link CanvasGestures}.
 */
public final class SchematicView extends Region {

    private static final double PAD_UNITS = 100;
    private static final double MIN_WIDTH_MM = 40;
    private static final double MAX_WIDTH_MM = 30000;
    private static final double UNITS_PER_MM = 10;
    private static final double WIRE_HIGHLIGHT_EXTRA = 24;
    private static final double WIRE_FOCUS_EXTRA = 40;
    private static final double HALO_OPACITY = 0.9;
    private static final double SELECT_WIDTH = 12;
    private static final double DEVICE_SELECT_WIDTH = 14;
    private static final double BEND_R = 30;
    private static final double START_RING_R = 34;
    private static final double TOOLTIP_DELAY_MS = 600;
    private static final double CACHE_IDLE_MS = 250;

    private final EditorModel model;
    private final Translate translate = new Translate();
    private final Scale scale = new Scale(1, 1, 0, 0);
    private final Group world = new Group();
    private final Group under = new Group();
    private final Group bodies = new Group();
    private final Group bodyParts = new Group();
    private final Group outlines = new Group();
    private final Group contacts = new Group();
    private final Group hits = new Group();
    private final Group handles = new Group();
    private final Group overlay = new Group();
    private final Group hoverLayer = new Group();
    private final Rectangle ghost = new Rectangle();
    private final Polyline rubber = new Polyline();
    private final Circle startRing = new Circle();
    private final Tooltip tooltip = new Tooltip();
    private final PauseTransition tooltipTimer = new PauseTransition(Duration.millis(TOOLTIP_DELAY_MS));
    private final PauseTransition cacheTimer = new PauseTransition(Duration.millis(CACHE_IDLE_MS));
    private final Map<String, Node> nodes = new HashMap<>();
    private final Map<String, Part> parts = new HashMap<>();
    private final Map<String, Node> wireExtras = new HashMap<>();
    private final StringProperty hint = new SimpleStringProperty();
    private final ObjectProperty<SchematicPalette> palette = new SimpleObjectProperty<>(SchematicPalette.LIGHT);
    private final CanvasGestures gestures;
    private final EventHandler<KeyEvent> modifierFilter;

    private EditorModel.Snapshot committed;
    private Drawing shown;
    private PanelContent shownContent;
    private PanelContent busbarsOf;
    private PanelContent energisedOf;
    private Set<String> energised = Set.of();
    private Set<String> invalidBusbars = Set.of();
    private boolean previewing;
    private boolean gestureActive;
    private boolean needsFit = true;
    private double viewScale = 1;
    private double tx;
    private double ty;
    private Target hovered;
    private Scene attachedScene;

    SchematicView(EditorModel model) {
        this.model = model;
        getStyleClass().add("schematic-view");
        setFocusTraversable(true);
        world.getTransforms().setAll(translate, scale);
        bodies.getChildren().addAll(bodyParts, outlines);
        overlay.getChildren().addAll(hoverLayer, ghost, rubber, startRing);
        world.getChildren().addAll(under, bodies, contacts, hits, handles, overlay);
        getChildren().add(world);
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);
        setMinSize(100, 100);
        for (Shape shape : new Shape[] {ghost, rubber, startRing}) {
            shape.setMouseTransparent(true);
            shape.setVisible(false);
        }
        hoverLayer.setMouseTransparent(true);
        ghost.setFill(null);
        ghost.getStrokeDashArray().setAll(30.0, 15.0);
        ghost.setStrokeWidth(10);
        rubber.setFill(null);
        rubber.setStrokeWidth(10);
        rubber.getStrokeDashArray().setAll(30.0, 20.0);
        startRing.setRadius(START_RING_R);
        startRing.setFill(null);
        startRing.setStrokeWidth(8);
        outlines.setMouseTransparent(true);
        tooltipTimer.setOnFinished(e -> showTooltip());
        cacheTimer.setOnFinished(e -> world.setCache(false));
        gestures = new CanvasGestures(this, model);
        modifierFilter = e -> {
            if (e.getCode() == KeyCode.CONTROL || e.getCode() == KeyCode.META) {
                gestures.modifierChanged(e.isControlDown() || e.isMetaDown());
            }
        };
        sceneProperty().addListener((o, was, now) -> {
            if (attachedScene != null) {
                attachedScene.removeEventFilter(KeyEvent.ANY, modifierFilter);
            }
            attachedScene = now;
            if (now != null) {
                now.addEventFilter(KeyEvent.ANY, modifierFilter);
            }
        });

        palette.addListener((o, was, now) -> {
            applyCanvas();
            refreshOverlays();
        });
        applyCanvas();
        committed = model.snapshotProperty().get();
        show(committed.drawing(), committed.content());
        model.snapshotProperty().addListener((o, was, now) -> {
            committed = now;
            if (!previewing) {
                show(now.drawing(), now.content());
            }
        });
        model.selectionProperty().addListener(o -> {
            refreshOverlays();
            rebuildHandles();
        });
        model.analysisProperty().addListener(o -> refreshOverlays());
        model.focusedWiresProperty().addListener(o -> refreshOverlays());
        model.translucentProperty().addListener(o -> {
            applyTranslucent();
            rebuildHits();
        });
        model.drawingProperty().addListener(o -> {
            refreshDrawingVisuals(null);
            rebuildHandles();
            updateCursor();
        });
        applyTranslucent();
    }

    // ---- API for the screen and the gestures ----

    /** The schematic colours of the theme. */
    ObjectProperty<SchematicPalette> paletteProperty() {
        return palette;
    }

    /** A hint for the user while a gesture is running (a drop problem, the wire-drawing help). */
    StringProperty hintProperty() {
        return hint;
    }

    Layout drawingLayout() {
        return shown.layout();
    }

    /** The committed drawing (not a preview). */
    EditorModel.Snapshot committed() {
        return committed;
    }

    PanelContent shownContent() {
        return shownContent;
    }

    /** The pointer position in drawing units. */
    Pt toUnits(double sceneX, double sceneY) {
        var p = world.sceneToLocal(sceneX, sceneY);
        return new Pt((int) Math.round(p.getX()), (int) Math.round(p.getY()));
    }

    void dispose() {
        if (attachedScene != null) {
            attachedScene.removeEventFilter(KeyEvent.ANY, modifierFilter);
            attachedScene = null;
        }
        tooltipTimer.stop();
        cacheTimer.stop();
        tooltip.hide();
    }

    // ---- showing a drawing ----

    /** Shows the committed state again after a gesture (or a failed drop). */
    void endPreview() {
        // a press-release without a drag shows nothing new: the hit and handle nodes must stay the same objects, or
        // JavaFX drops the MOUSE_CLICKED of a pressed node that was replaced meanwhile
        boolean changed = previewing || gestureActive;
        previewing = false;
        gestureActive = false;
        hint.set(null);
        ghost.setVisible(false);
        if (changed) {
            show(committed.drawing(), committed.content());
        }
    }

    /** Shows a preview of {@code content} (gesture): hits and handles stay as they were. */
    void preview(Drawing drawing, PanelContent content) {
        previewing = true;
        gestureActive = true;
        show(drawing, content);
    }

    /** Shows the committed drawing while a gesture goes on (no valid preview at the pointer). */
    void showCommitted() {
        previewing = false;
        show(committed.drawing(), committed.content());
    }

    void beginGesture() {
        gestureActive = true;
    }

    private void show(Drawing drawing, PanelContent content) {
        shown = drawing;
        shownContent = content;
        updateParts(drawing);
        refreshOverlays();
        if (!gestureActive) {
            rebuildHits();
            rebuildHandles();
        }
        if (needsFit && getWidth() > 0 && getHeight() > 0) {
            fit();
        }
    }

    private static boolean underKind(Part.Kind kind) {
        return switch (kind) {
            case SHEET, RAIL, ROW_BAND, WIRE -> true;
            default -> false;
        };
    }

    private static boolean contactKind(Part.Kind kind) {
        return switch (kind) {
            case CABLE_CONTACTS, BLOCK_CONTACTS, ELEMENT_CONTACTS, BUSBAR_FEEDS -> true;
            default -> false;
        };
    }

    private void updateParts(Drawing drawing) {
        Map<String, Part> next = new HashMap<>();
        List<Node> underNodes = new ArrayList<>();
        List<Node> bodyNodes = new ArrayList<>();
        List<Node> contactNodes = new ArrayList<>();
        for (Part part : drawing.parts()) {
            String key = part.kind() + ":" + part.id();
            Part old = parts.get(key);
            Node node = nodes.get(key);
            if (node == null || !part.equals(old)) {
                node = PartNodes.of(part);
                nodes.put(key, node);
                if (part.kind() == Part.Kind.WIRE) {
                    // the decorations of a rebuilt wire are re-added by refreshOverlays
                    wireExtras.remove(part.id());
                }
            }
            next.put(key, part);
            (underKind(part.kind()) ? underNodes : contactKind(part.kind()) ? contactNodes : bodyNodes).add(node);
        }
        nodes.keySet().retainAll(next.keySet());
        parts.clear();
        parts.putAll(next);
        setIfChanged(under, underNodes);
        setIfChanged(bodyParts, bodyNodes);
        setIfChanged(contacts, contactNodes);
    }

    private static void setIfChanged(Group group, List<Node> list) {
        if (!group.getChildren().equals(list)) {
            group.getChildren().setAll(list);
        }
    }

    private void applyCanvas() {
        setBackground(new Background(new BackgroundFill(Color.web(palette.get().canvas()), null, null)));
        Color selection = Color.web(palette.get().selection());
        rubber.setStroke(selection);
        startRing.setStroke(selection);
    }

    private void applyTranslucent() {
        bodies.setOpacity(model.translucentProperty().get() ? 0.35 : 1);
    }

    // ---- hits and handles ----

    private void rebuildHits() {
        if (shown == null || gestureActive) {
            return;
        }
        hits.getChildren().setAll(HitLayer.build(shown.layout(), shownContent, model.messages(),
                model.translucentProperty().get(), committed.tooltips()));
    }

    private void rebuildHandles() {
        if (gestureActive) {
            return;
        }
        handles.getChildren().clear();
        ItemRef sel = model.selectionProperty().get();
        if (shown == null || model.readOnly() || model.drawingProperty().get() != null) {
            return;
        }
        Layout layout = shown.layout();
        if (sel != null && sel.kind() == ItemRef.Kind.WIRE) {
            for (Wire wire : shownContent.wires()) {
                if (wire.id().equals(sel.id())) {
                    for (int k = 0; k < wire.bends().size(); k++) {
                        Circle c = new Circle(wire.bends().get(k).x(), wire.bends().get(k).y(), BEND_R);
                        c.setFill(Color.web(palette.get().sheet()));
                        c.setStroke(Color.web(palette.get().bend()));
                        c.setStrokeWidth(10);
                        c.setCursor(Cursor.MOVE);
                        c.setUserData(new Target.Bend(wire.id(), k, model.messages().get("editor.shape.bend", "n", k + 1)));
                        handles.getChildren().add(c);
                    }
                }
            }
        } else if (sel != null && sel.kind() == ItemRef.Kind.BUSBAR && !model.translucentProperty().get()) {
            BusbarBox box = layout.busbars().get(sel.id());
            if (box != null) {
                Rectangle r = new Rectangle(box.x() + box.w() - 14, box.y() + box.h() / 2.0 - 40, 28, 80);
                r.setArcWidth(16);
                r.setArcHeight(16);
                r.setFill(Color.web(palette.get().sheet()));
                r.setStroke(Color.web(palette.get().selection()));
                r.setStrokeWidth(8);
                r.setCursor(Cursor.H_RESIZE);
                r.setUserData(new Target.BusbarEdge(sel.id(), model.messages().get("editor.shape.busbarHandle")));
                handles.getChildren().add(r);
            }
        }
    }

    /** Moves the bend handles to the points of a wire being dragged. */
    void moveBendHandles(List<Pt> bends) {
        for (int k = 0; k < bends.size() && k < handles.getChildren().size(); k++) {
            if (handles.getChildren().get(k) instanceof Circle c) {
                c.setCenterX(bends.get(k).x());
                c.setCenterY(bends.get(k).y());
            }
        }
    }

    // ---- outlines, wire decorations ----

    private Rectangle outline(ItemRef ref, Color colour, boolean dashed) {
        double[] b = boundsOf(ref);
        if (b == null) {
            return null;
        }
        Rectangle r = new Rectangle(b[0], b[1], b[2], b[3]);
        r.setArcWidth(16);
        r.setArcHeight(16);
        r.setFill(null);
        r.setStroke(colour);
        r.setStrokeWidth(ref.kind() == ItemRef.Kind.ELEMENT ? DEVICE_SELECT_WIDTH : SELECT_WIDTH);
        if (dashed) {
            r.getStrokeDashArray().setAll(20.0, 10.0);
        }
        r.setMouseTransparent(true);
        return r;
    }

    /** x, y, w, h of an item in the shown layout, null when it has none (a wire) or does not exist. */
    private double[] boundsOf(ItemRef ref) {
        Layout layout = shown.layout();
        switch (ref.kind()) {
            case RAIL -> {
                for (RailBox r : layout.rails()) {
                    if (r.id().equals(ref.id())) {
                        return new double[] {r.x(), r.y(), r.w(), r.h()};
                    }
                }
            }
            case ELEMENT -> {
                ElementBox b = layout.elements().get(ref.id());
                return b == null ? null : new double[] {b.x(), b.y(), b.w(), b.h()};
            }
            case BLOCK -> {
                BlockBox b = layout.blocks().get(ref.id());
                return b == null ? null : new double[] {b.x(), b.y(), b.w(), b.h()};
            }
            case BUSBAR -> {
                BusbarBox b = layout.busbars().get(ref.id());
                return b == null ? null : new double[] {b.x(), b.y(), b.w(), b.h()};
            }
            case INPUT_CABLE, OUTPUT_CABLE -> {
                return cableBounds(layout, ref.id());
            }
            case CABLE_WIRE -> {
                var spot = layout.cableWires().get(ref.id());
                return spot == null ? null : cableBounds(layout, spot.cableId());
            }
            case WIRE -> {
                return null;
            }
        }
        return null;
    }

    private static double[] cableBounds(Layout layout, String cableId) {
        for (CableBox b : layout.cableBoxes()) {
            if (b.id().equals(cableId)) {
                return new double[] {b.x(), b.y(), b.w(), b.h()};
            }
        }
        return null;
    }

    /** The busbars with a problem in the shown content, computed live (also while a drag previews another count). */
    private Set<String> invalidBusbars() {
        if (busbarsOf != shownContent) {
            busbarsOf = shownContent;
            invalidBusbars = BusbarIssues.live(shownContent).keySet();
        }
        return invalidBusbars;
    }

    /** The energised wires of the shown content, computed live (also while a drag previews another content). */
    private Set<String> energisedWires() {
        if (energisedOf != shownContent) {
            energisedOf = shownContent;
            energised = Energisation.energisedWires(shownContent);
        }
        return energised;
    }

    /** What the decoration of a wire depends on (read once per refresh). */
    private record WireLook(Set<String> focused, Set<ItemRef> invalid, ItemRef selected, Set<String> energised,
                            Color selection, Color error) {
    }

    private WireLook wireLook(Set<ItemRef> invalid) {
        SchematicPalette p = palette.get();
        return new WireLook(model.focusedWiresProperty().get(), invalid, model.selectionProperty().get(),
                // an energised wire gets a casing (both themes); the others none
                energisedWires(), Color.web(p.selection()), Color.web(p.error()));
    }

    private Set<ItemRef> invalidItems() {
        Set<ItemRef> invalid = new HashSet<>(model.analysisProperty().get().violationItems());
        for (String id : invalidBusbars()) {
            invalid.add(new ItemRef(ItemRef.Kind.BUSBAR, id));
        }
        return invalid;
    }

    /** Rebuilds the selection and violation outlines and the wire decorations (cheap; no part is rebuilt). */
    void refreshOverlays() {
        if (shown == null) {
            return;
        }
        Set<ItemRef> invalid = invalidItems();
        WireLook look = wireLook(invalid);
        outlines.getChildren().clear();
        for (ItemRef ref : invalid) {
            Rectangle r = outline(ref, look.error(), true);
            if (r != null) {
                outlines.getChildren().add(r);
            }
        }
        ItemRef sel = look.selected();
        if (sel != null) {
            Rectangle r = outline(sel, look.selection(), false);
            if (r != null) {
                outlines.getChildren().add(r);
            }
        }
        // wire decorations: selection, violation and the focused short-circuit group go under the wire itself
        for (var entry : wireExtras.entrySet()) {
            Node group = nodes.get(Part.Kind.WIRE + ":" + entry.getKey());
            if (group instanceof Group g) {
                g.getChildren().remove(entry.getValue());
            }
        }
        wireExtras.clear();
        Map<String, Wire> byId = new HashMap<>();
        for (Wire w : shownContent.wires()) {
            byId.put(w.id(), w);
        }
        Set<String> decorated = new HashSet<>(look.focused());
        decorated.addAll(look.energised());
        invalid.stream().filter(r -> r.kind() == ItemRef.Kind.WIRE).forEach(r -> decorated.add(r.id()));
        if (sel != null && sel.kind() == ItemRef.Kind.WIRE) {
            decorated.add(sel.id());
        }
        for (String id : decorated) {
            Wire wire = byId.get(id);
            if (wire != null) {
                decorate(wire, look);
            }
        }
    }

    /** Adds the decoration of one wire (casing, focus halo, selection / violation highlight) under its drawing. */
    private void decorate(Wire wire, WireLook look) {
        String id = wire.id();
        Node node = nodes.get(Part.Kind.WIRE + ":" + id);
        if (!(node instanceof Group group)) {
            return;
        }
        var points = Terminals.wirePolyline(shown.layout(), wire);
        if (points.isEmpty()) {
            return;
        }
        Group extra = new Group();
        double width = Styles.wireWidth(wire.crossSection());
        Path path = PartNodes.path(PathCommand.rounded(points.get()));
        path.setStrokeLineJoin(StrokeLineJoin.ROUND);
        if (look.focused().contains(id)) {
            Path halo = PartNodes.path(PathCommand.rounded(points.get()));
            halo.setStroke(Color.web(Colours.SHORT_CIRCUIT_HALO, HALO_OPACITY));
            halo.setStrokeWidth(width + WIRE_FOCUS_EXTRA);
            halo.setStrokeLineJoin(StrokeLineJoin.ROUND);
            extra.getChildren().add(halo);
        }
        if (look.energised().contains(id)) {
            Path outline = PartNodes.path(PathCommand.rounded(points.get()));
            outline.setStroke(Color.web(palette.get().casing()));
            outline.setStrokeWidth(width + SchematicArt.CASING_EXTRA);
            outline.setStrokeLineJoin(StrokeLineJoin.ROUND);
            extra.getChildren().add(outline);
        }
        ItemRef sel = look.selected();
        boolean bad = look.invalid().contains(new ItemRef(ItemRef.Kind.WIRE, id));
        if (bad || (sel != null && sel.kind() == ItemRef.Kind.WIRE && sel.id().equals(id))) {
            Color base = bad ? look.error() : look.selection();
            path.setStroke(new Color(base.getRed(), base.getGreen(), base.getBlue(), 0.45));
            path.setStrokeWidth(width + WIRE_HIGHLIGHT_EXTRA);
            extra.getChildren().add(path);
        }
        extra.setMouseTransparent(true);
        group.getChildren().add(0, extra);
        wireExtras.put(id, extra);
    }

    /**
     * Shows one wire with other bends (a bend drag) without rebuilding the rest of the drawing: only the drawing of
     * that wire and its decoration are replaced; the layout is the committed one (a bend never moves it).
     */
    void previewWire(Part part, PanelContent content) {
        previewing = true;
        gestureActive = true;
        shownContent = content;
        String key = part.kind() + ":" + part.id();
        Node old = nodes.get(key);
        Node node = PartNodes.of(part);
        nodes.put(key, node);
        parts.put(key, part);
        wireExtras.remove(part.id());
        int at = under.getChildren().indexOf(old);
        if (at >= 0) {
            under.getChildren().set(at, node);
        }
        for (Wire wire : content.wires()) {
            if (wire.id().equals(part.id())) {
                decorate(wire, wireLook(invalidItems()));
            }
        }
    }

    // ---- gesture visuals ----

    void showGhost(double x, double y, double w, double h, boolean copy) {
        Color colour = Color.web(copy ? palette.get().selection() : palette.get().error());
        ghost.setX(x);
        ghost.setY(y);
        ghost.setWidth(w);
        ghost.setHeight(h);
        ghost.setStroke(colour);
        ghost.setFill(new Color(colour.getRed(), colour.getGreen(), colour.getBlue(), 0.15));
        ghost.setVisible(true);
    }

    void hideGhost() {
        ghost.setVisible(false);
    }

    /** Draws the wire being drawn: the start ring and the rubber band through the placed bends to the pointer. */
    void refreshDrawingVisuals(Pt pointer) {
        EditorModel.WireDrawing d = model.drawingProperty().get();
        if (d == null || shown == null) {
            rubber.setVisible(false);
            startRing.setVisible(false);
            hint.set(null);
            return;
        }
        var start = Terminals.endpointPoint(committed.drawing().layout(), d.start());
        if (start.isEmpty()) {
            return;
        }
        startRing.setCenterX(start.get().x());
        startRing.setCenterY(start.get().y());
        startRing.setVisible(true);
        rubber.setStroke(Color.web(Colours.of(d.colour())));
        List<Double> points = new ArrayList<>();
        points.add((double) start.get().x());
        points.add((double) start.get().y());
        Pt last = start.get();
        for (Pt b : d.bends()) {
            points.add((double) b.x());
            points.add((double) b.y());
            last = b;
        }
        if (pointer != null) {
            Pt end = Routes.snapToAxis(last, pointer);
            points.add((double) end.x());
            points.add((double) end.y());
        }
        rubber.getPoints().setAll(points);
        rubber.setVisible(true);
        hint.set(model.messages().get("editor.canvas.drawingHint"));
    }

    // ---- hover ----

    void hover(Target target, double screenX, double screenY) {
        if (target instanceof Target.Background) {
            target = null;
        }
        if (Objects.equals(target, hovered)) {
            return;
        }
        hovered = target;
        hoverLayer.getChildren().clear();
        tooltipTimer.stop();
        tooltip.hide();
        if (target != null) {
            Color selection = Color.web(palette.get().selection());
            Color hoverColour = Color.web(palette.get().hover());
            switch (target) {
                case Target.Terminal t -> {
                    Circle c = new Circle(t.at().x(), t.at().y(), t.radius());
                    c.setFill(new Color(selection.getRed(), selection.getGreen(), selection.getBlue(), 0.3));
                    hoverLayer.getChildren().add(c);
                }
                case Target.Toggle t -> {
                    Rectangle r = new Rectangle(t.x(), t.y(), t.w(), t.h());
                    r.setArcWidth(16);
                    r.setArcHeight(16);
                    r.setFill(new Color(selection.getRed(), selection.getGreen(), selection.getBlue(), 0.12));
                    hoverLayer.getChildren().add(r);
                }
                case Target.Item item -> {
                    Rectangle r = outline(item.ref(), hoverColour, false);
                    if (r != null) {
                        r.setStrokeWidth(6);
                        hoverLayer.getChildren().add(r);
                    }
                }
                default -> { }
            }
            if (!target.title().isEmpty()) {
                tooltip.setText(target.title());
                lastScreenX = screenX;
                lastScreenY = screenY;
                tooltipTimer.playFromStart();
            }
        }
        updateCursor();
    }

    private double lastScreenX;
    private double lastScreenY;

    private void showTooltip() {
        if (getScene() != null && getScene().getWindow() != null && hovered != null) {
            tooltip.show(this, lastScreenX + 12, lastScreenY + 16);
        }
    }

    void hideTooltip() {
        tooltipTimer.stop();
        tooltip.hide();
    }

    void updateCursor() {
        Target t = hovered;
        if (model.drawingProperty().get() != null) {
            setCursor(Cursor.CROSSHAIR);
        } else if (t instanceof Target.Terminal) {
            setCursor(model.readOnly() ? Cursor.DEFAULT : Cursor.CROSSHAIR);
        } else if (t instanceof Target.Bend) {
            setCursor(Cursor.MOVE);
        } else if (t instanceof Target.BusbarEdge) {
            setCursor(Cursor.H_RESIZE);
        } else if (t instanceof Target.Item || t instanceof Target.Toggle) {
            setCursor(Cursor.HAND);
        } else {
            setCursor(Cursor.DEFAULT);
        }
    }

    /** The target under a mouse event. */
    Target targetOf(MouseEvent e) {
        Object picked = e.getTarget();
        Node node = picked instanceof Node n ? n : null;
        while (node != null && node != this) {
            if (node.getUserData() instanceof Target target) {
                return target;
            }
            node = node.getParent();
        }
        return new Target.Background();
    }

    // ---- viewport ----

    private void applyTransform() {
        translate.setX(tx);
        translate.setY(ty);
        scale.setX(viewScale);
        scale.setY(viewScale);
    }

    /** Fits the drawing (with its bends) into the view. */
    void fit() {
        if (shown == null || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        var b = committed.drawing().bounds();
        double w = b.w() + 2 * PAD_UNITS;
        double h = b.h() + 2 * PAD_UNITS;
        viewScale = clampScale(Math.min(getWidth() / w, getHeight() / h));
        tx = (getWidth() - w * viewScale) / 2 - (b.x() - PAD_UNITS) * viewScale;
        ty = (getHeight() - h * viewScale) / 2 - (b.y() - PAD_UNITS) * viewScale;
        needsFit = false;
        applyTransform();
    }

    private double clampScale(double s) {
        double min = getWidth() / (MAX_WIDTH_MM * UNITS_PER_MM);
        double max = getWidth() / (MIN_WIDTH_MM * UNITS_PER_MM);
        return Math.max(min, Math.min(max, s));
    }

    /** Zooms around a point of the view (pixels); {@code factor} below 1 zooms in. */
    void zoomAt(double px, double py, double factor) {
        double next = clampScale(viewScale / factor);
        double ux = (px - tx) / viewScale;
        double uy = (py - ty) / viewScale;
        viewScale = next;
        tx = px - ux * next;
        ty = py - uy * next;
        applyTransform();
        cacheDuringGesture();
    }

    /** Centres the view on an item when it is not in the visible area (a violation that was clicked in the list). */
    void reveal(ItemRef ref) {
        double[] b = ref.kind() == ItemRef.Kind.WIRE ? wireBounds(ref.id()) : boundsOf(ref);
        if (b == null || getWidth() <= 0) {
            return;
        }
        double cx = (b[0] + b[2] / 2) * viewScale + tx;
        double cy = (b[1] + b[3] / 2) * viewScale + ty;
        if (cx < 0 || cy < 0 || cx > getWidth() || cy > getHeight()) {
            tx += getWidth() / 2 - cx;
            ty += getHeight() / 2 - cy;
            applyTransform();
        }
    }

    private double[] wireBounds(String id) {
        for (Wire wire : shownContent.wires()) {
            if (wire.id().equals(id)) {
                var points = Terminals.wirePolyline(shown.layout(), wire);
                if (points.isPresent()) {
                    double minX = Double.MAX_VALUE;
                    double minY = Double.MAX_VALUE;
                    double maxX = -Double.MAX_VALUE;
                    double maxY = -Double.MAX_VALUE;
                    for (Pt p : points.get()) {
                        minX = Math.min(minX, p.x());
                        minY = Math.min(minY, p.y());
                        maxX = Math.max(maxX, p.x());
                        maxY = Math.max(maxY, p.y());
                    }
                    return new double[] {minX, minY, maxX - minX, maxY - minY};
                }
            }
        }
        return null;
    }

    void zoomButton(double factor) {
        zoomAt(getWidth() / 2, getHeight() / 2, factor);
    }

    double panX() {
        return tx;
    }

    double panY() {
        return ty;
    }

    void panTo(double x, double y) {
        tx = x;
        ty = y;
        applyTransform();
    }

    /** Caches the world as a bitmap while the view is panned or zoomed, so the gesture stays fluid. */
    void cacheDuringGesture() {
        world.setCache(true);
        world.setCacheHint(CacheHint.SPEED);
        cacheTimer.playFromStart();
    }

    void endPan() {
        world.setCache(false);
    }

    @Override
    protected double computePrefWidth(double height) {
        return 400;
    }

    @Override
    protected double computePrefHeight(double width) {
        return 300;
    }

    @Override
    protected void layoutChildren() {
        if (needsFit && shown != null) {
            fit();
        }
        applyTransform();
    }
}
