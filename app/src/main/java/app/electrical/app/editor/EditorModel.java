package app.electrical.app.editor;

import app.electrical.app.Background;
import app.electrical.app.i18n.Messages;
import app.electrical.app.panels.PanelsModel;
import app.electrical.app.panels.StoreErrors;
import app.electrical.core.editor.Actions;
import app.electrical.core.editor.Busbars;
import app.electrical.core.editor.Command;
import app.electrical.core.editor.CommandResult;
import app.electrical.core.editor.Creation;
import app.electrical.core.editor.EditorSession;
import app.electrical.core.editor.IdSupplier;
import app.electrical.core.editor.ItemRef;
import app.electrical.core.editor.Placement;
import app.electrical.core.editor.Rejection;
import app.electrical.core.editor.ViolationItems;
import app.electrical.core.geometry.Drawing;
import app.electrical.core.geometry.Pt;
import app.electrical.core.geometry.SchematicArt;
import app.electrical.core.geometry.SchematicPalette;
import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.Device;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.Limits;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Phases;
import app.electrical.core.model.Rail;
import app.electrical.core.model.Row;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.model.WireColour;
import app.electrical.core.shortcircuit.ShortCircuit;
import app.electrical.core.shortcircuit.ShortCircuitChecker;
import app.electrical.core.storage.SaveResult;
import app.electrical.core.summary.Translate;
import app.electrical.core.validation.PanelValidator;
import app.electrical.core.validation.Violation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import javafx.animation.PauseTransition;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.util.Duration;

/**
 * The open panel while it is edited: an {@link EditorSession} with observable state for the UI (selection, drawing
 * snapshot, analysis, notices, the wire being drawn, toolbar settings). Everything here runs on the FX thread; the
 * short-circuit check and the validation run on the {@link Background} worker and are cached per (immutable) content,
 * so undo and redo reuse them. A command is applied once per user action: gestures and field edits preview with the
 * pure {@link Command#apply} and only the final value reaches {@link #run}.
 */
public final class EditorModel {

    /** What the add actions can create; used for the disabled reasons and the toolbar. */
    enum Add {
        RAIL, INPUT_CABLE, OUTPUT_CABLE, BREAKER, RCD, VOLTAGE_RELAY, RCBO, SWITCH, CONTACTOR, IMPULSE_RELAY, SPD,
        SOCKET, LAMP, ATS, BLOCK, ROW_BLOCK_TOP, ROW_BLOCK_BOTTOM, BUSBAR
    }

    /** The drawing of a content (with the halos and the colours it was built with) and the cable tooltips. */
    record Snapshot(PanelContent content, Drawing drawing, Map<String, String> tooltips,
                    Set<String> shortCircuitWires, SchematicPalette palette) {
    }

    /** Short circuits and violations of one content (computed off the FX thread). */
    record Analysis(PanelContent content, List<ShortCircuit> shortCircuits, Set<String> shortCircuitWires,
                    List<Violation> violations, Set<ItemRef> violationItems, List<Violation> generalViolations) {

        static Analysis of(PanelContent content) {
            List<ShortCircuit> circuits = ShortCircuitChecker.check(content);
            Set<String> wires = new HashSet<>();
            circuits.forEach(group -> wires.addAll(group.wireIds()));
            List<Violation> violations = PanelValidator.validateContent(content);
            Set<ItemRef> items = new HashSet<>();
            List<Violation> general = new ArrayList<>();
            for (Violation v : violations) {
                Optional<ItemRef> item = ViolationItems.resolve(content, v.path());
                if (item.isPresent()) {
                    items.add(item.get());
                } else {
                    general.add(v);
                }
            }
            return new Analysis(content, circuits, wires, violations, items, general);
        }
    }

    /** A message shown for a while over the canvas. */
    record Notice(String text, boolean error) {
    }

    /** A wire being drawn: the start contact, the bends placed so far and its colour. */
    record WireDrawing(Endpoint start, List<Pt> bends, WireColour colour, PanelContent startedOn) {
        WireDrawing {
            bends = List.copyOf(bends);
        }
    }

    private static final double NOTICE_SECONDS = 8;
    private static final int CACHE_SIZE = 40;
    private final Messages messages;
    private final Background background;
    private final EditorSession session;
    private final Actions actions = new Actions(IdSupplier.random());
    private final String panelId;
    private final Map<PanelContent, Analysis> analysisCache = new IdentityHashMap<>();
    private final List<PanelContent> cacheOrder = new ArrayList<>();
    private final PauseTransition noticeTimer = new PauseTransition(Duration.seconds(NOTICE_SECONDS));
    private StoredPanel stored;
    private int quiet;
    private boolean analysing;

    private final ObjectProperty<Snapshot> snapshot = new SimpleObjectProperty<>();
    private final ObjectProperty<Analysis> analysis = new SimpleObjectProperty<>();
    private final ObjectProperty<ItemRef> selection = new SimpleObjectProperty<>();
    private final BooleanProperty dirty = new SimpleBooleanProperty();
    private final BooleanProperty canUndo = new SimpleBooleanProperty();
    private final BooleanProperty canRedo = new SimpleBooleanProperty();
    private final ObjectProperty<String> undoLabel = new SimpleObjectProperty<>();
    private final ObjectProperty<String> redoLabel = new SimpleObjectProperty<>();
    private final BooleanProperty translucent = new SimpleBooleanProperty();
    private final ObjectProperty<SchematicPalette> palette;
    private final ObjectProperty<WireColour> wireColour = new SimpleObjectProperty<>(WireColour.BROWN);
    private final ObjectProperty<CrossSection> wireCrossSection = new SimpleObjectProperty<>(CrossSection.MM2_2_5);
    private final IntegerProperty phaseMode = new SimpleIntegerProperty(1);
    private final ObjectProperty<WireDrawing> drawing = new SimpleObjectProperty<>();
    private final ObjectProperty<Set<String>> focusedWires = new SimpleObjectProperty<>(Set.of());
    private final ObjectProperty<Notice> notice = new SimpleObjectProperty<>();
    private final BooleanProperty saving = new SimpleBooleanProperty();

    /**
     * @param session         the editing session (a kept one with unsaved changes, or a fresh one)
     * @param initial         the analysis of the session's content (computed off the FX thread)
     * @param initialSnapshot the drawing of the session's content
     */
    EditorModel(Messages messages, Background background, StoredPanel stored, EditorSession session,
                Analysis initial, Snapshot initialSnapshot) {
        this.messages = messages;
        this.background = background;
        this.stored = stored;
        this.panelId = stored.id();
        this.session = session;
        this.palette = new SimpleObjectProperty<>(initialSnapshot.palette());
        noticeTimer.setOnFinished(e -> notice.set(null));
        remember(initial);
        analysis.set(initial);
        snapshot.set(initialSnapshot);
        syncFlags();
        wireColour.addListener((o, was, now) -> {
            WireDrawing d = drawing.get();
            if (d != null) {
                drawing.set(new WireDrawing(d.start(), d.bends(), now, d.startedOn()));
            }
        });
        selection.addListener((o, was, now) -> {
            Set<String> focused = focusedWires.get();
            if (!focused.isEmpty() && !(now != null && now.kind() == ItemRef.Kind.WIRE && focused.contains(now.id()))) {
                focusedWires.set(Set.of());
            }
        });
        analysis.addListener((o, was, now) -> {
            Set<String> focused = focusedWires.get();
            if (!focused.isEmpty() && focused.stream().noneMatch(now.shortCircuitWires()::contains)) {
                focusedWires.set(Set.of());
            }
        });
        palette.addListener(o -> refreshSnapshot());
    }

    // ---- observable state ----

    ObjectProperty<Snapshot> snapshotProperty() {
        return snapshot;
    }

    /** The schematic colours the drawing is built with (bound to the theme by the screen). */
    ObjectProperty<SchematicPalette> paletteProperty() {
        return palette;
    }

    ObjectProperty<Analysis> analysisProperty() {
        return analysis;
    }

    ObjectProperty<ItemRef> selectionProperty() {
        return selection;
    }

    BooleanProperty dirtyProperty() {
        return dirty;
    }

    BooleanProperty canUndoProperty() {
        return canUndo;
    }

    BooleanProperty canRedoProperty() {
        return canRedo;
    }

    ObjectProperty<String> undoLabelProperty() {
        return undoLabel;
    }

    ObjectProperty<String> redoLabelProperty() {
        return redoLabel;
    }

    BooleanProperty translucentProperty() {
        return translucent;
    }

    ObjectProperty<WireColour> wireColourProperty() {
        return wireColour;
    }

    ObjectProperty<CrossSection> wireCrossSectionProperty() {
        return wireCrossSection;
    }

    IntegerProperty phaseModeProperty() {
        return phaseMode;
    }

    ObjectProperty<WireDrawing> drawingProperty() {
        return drawing;
    }

    ObjectProperty<Set<String>> focusedWiresProperty() {
        return focusedWires;
    }

    ObjectProperty<Notice> noticeProperty() {
        return notice;
    }

    BooleanProperty savingProperty() {
        return saving;
    }

    Messages messages() {
        return messages;
    }

    StoredPanel stored() {
        return stored;
    }

    /** The panel was renamed: the saved panel keeps the content, only its name and metadata changed. */
    void noteRenamed(StoredPanel renamed) {
        stored = renamed;
    }

    String panelId() {
        return panelId;
    }

    boolean readOnly() {
        return session.readOnly();
    }

    EditorSession session() {
        return session;
    }

    PanelContent content() {
        return session.content();
    }

    Phases phases() {
        return phaseMode.get() == 3 ? Phases.THREE : Phases.ONE;
    }

    // ---- analysis and snapshot ----

    private void remember(Analysis result) {
        if (analysisCache.put(result.content(), result) == null) {
            cacheOrder.add(result.content());
            if (cacheOrder.size() > CACHE_SIZE) {
                analysisCache.remove(cacheOrder.remove(0));
            }
        }
    }

    /** The drawing and tooltips of a content; uses only the immutable texts, so it may run on any thread. */
    static Snapshot snapshotOf(Translate texts, PanelContent content, Set<String> shortCircuitWires,
                               SchematicPalette palette) {
        return new Snapshot(content, SchematicArt.of(content, DrawingCaptions.of(texts), shortCircuitWires, palette),
                CableTooltips.of(texts, content), shortCircuitWires, palette);
    }

    private Snapshot snapshotOf(PanelContent content, Set<String> shortCircuitWires) {
        return snapshotOf(messages.texts(), content, shortCircuitWires, palette.get());
    }

    /**
     * The drawing of any content (a gesture preview) with the current halos and colours, built off the FX thread;
     * {@code onReady} runs on the FX thread.
     */
    void drawingOfLater(PanelContent content, Consumer<Drawing> onReady) {
        Translate texts = messages.texts();
        Set<String> wires = analysis.get().shortCircuitWires();
        SchematicPalette colours = palette.get();
        background.run(() -> SchematicArt.of(content, DrawingCaptions.of(texts), wires, colours), onReady,
                failure -> { });
    }

    /** Rebuilds the exposed state after the session content changed (apply, undo, redo, save). */
    private void sync() {
        PanelContent content = session.content();
        Analysis known = analysisCache.get(content);
        Set<String> wires = (known != null ? known : analysis.get()).shortCircuitWires();
        snapshot.set(snapshotOf(content, wires));
        syncFlags();
        ItemRef sel = selection.get();
        if (sel != null && !session.exists(sel)) {
            selection.set(null);
        }
        WireDrawing d = drawing.get();
        if (d != null && (d.startedOn() != content || session.readOnly())) {
            drawing.set(null);
        }
        if (known != null) {
            adopt(known);
        } else {
            requestAnalysis();
        }
    }

    /**
     * Analyses the latest content off the FX thread. Runs do not pile up: while one is running, newer edits only
     * remember that the content moved on, and the finishing run starts one analysis for the latest content.
     */
    private void requestAnalysis() {
        if (analysing) {
            return;
        }
        PanelContent content = session.content();
        Analysis known = analysisCache.get(content);
        if (known != null) {
            adopt(known);
            return;
        }
        analysing = true;
        background.run(() -> Analysis.of(content), result -> {
            analysing = false;
            remember(result);
            if (result.content() == session.content()) {
                adopt(result);
            } else {
                requestAnalysis();
            }
        }, failure -> analysing = false);
    }

    private void adopt(Analysis result) {
        analysis.set(result);
        if (!result.shortCircuitWires().equals(snapshot.get().shortCircuitWires())) {
            refreshSnapshot();
        }
    }

    /** Rebuilds the drawing of the current content with the current halos and colours, off the FX thread. */
    private void refreshSnapshot() {
        PanelContent content = session.content();
        Set<String> wires = analysis.get().shortCircuitWires();
        SchematicPalette colours = palette.get();
        Snapshot shown = snapshot.get();
        if (shown.content() == content && shown.shortCircuitWires().equals(wires) && shown.palette().equals(colours)) {
            return;
        }
        Translate texts = messages.texts();
        background.run(() -> snapshotOf(texts, content, wires, colours), result -> {
            if (result.content() == session.content() && result.shortCircuitWires().equals(
                    analysis.get().shortCircuitWires()) && result.palette().equals(palette.get())) {
                snapshot.set(result);
            }
        }, failure -> { });
    }

    private void syncFlags() {
        dirty.set(session.dirty());
        canUndo.set(session.canUndo());
        canRedo.set(session.canRedo());
        undoLabel.set(session.undoLabel().orElse(null));
        redoLabel.set(session.redoLabel().orElse(null));
    }

    // ---- notices ----

    void say(String text, boolean error) {
        notice.set(new Notice(text, error));
        noticeTimer.playFromStart();
    }

    void stopTimers() {
        noticeTimer.stop();
    }

    /** Runs {@code action} without reporting {@code notFound} rejections (a pending edit of an item deleted elsewhere). */
    void quietly(Runnable action) {
        quiet++;
        try {
            action.run();
        } finally {
            quiet--;
        }
    }

    // ---- commands ----

    /** Applies a command as one history entry; reports rejections and cascades. */
    CommandResult run(Command command, String label) {
        CommandResult result = session.apply(command, label);
        switch (result) {
            case CommandResult.Rejected rejected -> {
                if (!(quiet > 0 && rejected.reason() == Rejection.NOT_FOUND)) {
                    say(EditorTexts.rejection(messages, rejected), true);
                }
            }
            case CommandResult.Applied applied -> {
                if (applied.removedWires() > 0) {
                    say(EditorTexts.removedWires(messages, applied.removedWires()), false);
                }
                sync();
            }
        }
        return result;
    }

    /** The command's outcome on the current content without recording anything (gesture preview). */
    CommandResult preview(Command command) {
        return command.apply(session.content());
    }

    void select(ItemRef ref) {
        selection.set(ref);
    }

    private void runPlanned(Actions.Planned planned) {
        CommandResult result = run(planned.command(), planned.label());
        if (result.ok()) {
            planned.created().ifPresent(selection::set);
        }
    }

    void undo() {
        WireDrawing d = drawing.get();
        if (d != null) {
            if (d.bends().isEmpty()) {
                drawing.set(null);
            } else {
                removeLastBend();
            }
            return;
        }
        if (session.undo().isPresent()) {
            sync();
        }
    }

    void redo() {
        if (drawing.get() == null && session.redo().isPresent()) {
            sync();
        }
    }

    void removeLastBend() {
        WireDrawing d = drawing.get();
        if (d != null && !d.bends().isEmpty()) {
            drawing.set(new WireDrawing(d.start(), d.bends().subList(0, d.bends().size() - 1), d.colour(),
                    d.startedOn()));
        }
    }

    void cancelDrawing() {
        drawing.set(null);
    }

    void deleteSelected() {
        ItemRef ref = selection.get();
        if (ref != null) {
            Actions.Planned planned = Actions.remove(ref);
            run(planned.command(), planned.label());
        }
    }

    // ---- add actions ----

    private Optional<Rail> targetRail() {
        return Actions.targetRail(session.content(), Optional.ofNullable(selection.get()));
    }

    private Optional<Device> busbarAnchor() {
        ItemRef sel = selection.get();
        if (sel == null || sel.kind() != ItemRef.Kind.ELEMENT) {
            return Optional.empty();
        }
        for (Rail rail : session.content().rails()) {
            for (var element : rail.elements()) {
                if (element.id().equals(sel.id()) && element instanceof Device device) {
                    return Optional.of(device);
                }
            }
        }
        return Optional.empty();
    }

    /** Why an add action is unavailable now, empty when it is available. */
    Optional<String> reason(Add what) {
        PanelContent c = session.content();
        if (session.readOnly()) {
            return Optional.of(messages.get("editor.readOnly"));
        }
        Phases mode = phases();
        return switch (what) {
            case RAIL -> c.rails().size() >= Limits.MAX_RAILS
                    ? Optional.of(messages.get("editor.reason.railLimit", "max", Limits.MAX_RAILS)) : Optional.empty();
            case INPUT_CABLE -> c.inputCables().size() >= Limits.MAX_INPUT_CABLES
                    ? Optional.of(messages.get("editor.reason.cableLimit", "max", Limits.MAX_INPUT_CABLES))
                    : Optional.empty();
            case OUTPUT_CABLE -> c.outputCables().size() >= Limits.MAX_OUTPUT_CABLES
                    ? Optional.of(messages.get("editor.reason.cableLimit", "max", Limits.MAX_OUTPUT_CABLES))
                    : Optional.empty();
            case BREAKER -> space(Creation.deviceDefaults(DeviceStyle.BREAKER, mode).widthModules());
            case RCD -> space(Creation.deviceDefaults(DeviceStyle.RCD, mode).widthModules());
            case VOLTAGE_RELAY -> space(Creation.deviceDefaults(DeviceStyle.VOLTAGE_RELAY, mode).widthModules());
            case RCBO -> space(Creation.deviceDefaults(DeviceStyle.RCBO, mode).widthModules());
            case SWITCH -> space(Creation.deviceDefaults(DeviceStyle.SWITCH, mode).widthModules());
            case CONTACTOR -> space(Creation.deviceDefaults(DeviceStyle.CONTACTOR, mode).widthModules());
            case IMPULSE_RELAY -> space(Creation.deviceDefaults(DeviceStyle.IMPULSE_RELAY, mode).widthModules());
            case SPD -> space(Creation.accessoryDefaultWidth(AccessoryType.SPD,
                    Creation.accessoryPhases(AccessoryType.SPD, mode)));
            case SOCKET -> space(Creation.accessoryDefaultWidth(AccessoryType.SOCKET,
                    Creation.accessoryPhases(AccessoryType.SOCKET, mode)));
            case LAMP -> space(Creation.accessoryDefaultWidth(AccessoryType.LAMP,
                    Creation.accessoryPhases(AccessoryType.LAMP, mode)));
            case ATS -> space(Creation.atsDefaultWidth(mode));
            case BLOCK -> space(Creation.NEW_BLOCK_WIDTH);
            case ROW_BLOCK_TOP -> rowReason(Row.TOP);
            case ROW_BLOCK_BOTTOM -> rowReason(Row.BOTTOM);
            case BUSBAR -> busbarReason();
        };
    }

    private Optional<String> space(int width) {
        Optional<Rail> rail = targetRail();
        if (rail.isEmpty()) {
            return Optional.of(messages.get("editor.reason.addRailFirst"));
        }
        return Placement.firstFreeOffset(rail.get(), session.content().railWidthModules(), width).isEmpty()
                ? Optional.of(messages.get("editor.reason.noRoom")) : Optional.empty();
    }

    private Optional<String> rowReason(Row row) {
        PanelContent c = session.content();
        String rowName = messages.get("domain.rowIn." + row.code());
        if (c.row(row).size() >= Limits.MAX_ROW_BLOCKS) {
            return Optional.of(messages.get("editor.reason.rowBlockLimit", "max", Limits.MAX_ROW_BLOCKS, "row", rowName));
        }
        return Placement.firstFreeRowOffset(c.row(row), c.railWidthModules(), Creation.newRowBlock("", 0).widthModules())
                .isEmpty() ? Optional.of(messages.get("editor.reason.rowNoRoom", "row", rowName)) : Optional.empty();
    }

    private Optional<String> busbarReason() {
        Optional<Device> anchor = busbarAnchor();
        if (anchor.isEmpty()) {
            return Optional.of(messages.get("editor.reason.busbarSelect"));
        }
        if (anchor.get().hasCoil()) {
            return Optional.of(messages.get("editor.reason.busbarCoil"));
        }
        Rail rail = targetRail().orElseThrow();
        if (rail.busbars().size() >= Limits.MAX_BUSBARS_PER_RAIL) {
            return Optional.of(messages.get("editor.reason.busbarLimit", "max", Limits.MAX_BUSBARS_PER_RAIL));
        }
        return Busbars.maxCount(rail, anchor.get().id()) < Limits.MIN_BUSBAR_COUNT
                ? Optional.of(messages.get("editor.reason.busbarNoNeighbour")) : Optional.empty();
    }

    void addRail() {
        runPlanned(actions.addRail());
    }

    void addDevice(DeviceStyle style) {
        targetRail().ifPresentOrElse(rail -> runPlanned(actions.addDevice(session.content(), rail, style, phases())),
                () -> say(messages.get("editor.reason.addRailFirst"), true));
    }

    void addAccessory(AccessoryType type) {
        targetRail().ifPresentOrElse(rail -> runPlanned(actions.addAccessory(session.content(), rail, type, phases())),
                () -> say(messages.get("editor.reason.addRailFirst"), true));
    }

    void addAts() {
        targetRail().ifPresentOrElse(rail -> runPlanned(actions.addAts(session.content(), rail, phases())),
                () -> say(messages.get("editor.reason.addRailFirst"), true));
    }

    void addBlock() {
        targetRail().ifPresentOrElse(rail -> runPlanned(actions.addRailBlock(session.content(), rail)),
                () -> say(messages.get("editor.reason.addRailFirst"), true));
    }

    void addRowBlock(Row row) {
        runPlanned(actions.addRowBlock(session.content(), row));
    }

    void addBusbar(BusbarType type) {
        busbarAnchor().ifPresentOrElse(anchor -> runPlanned(actions.addBusbar(type, anchor.id())),
                () -> say(messages.get("editor.reason.busbarSelect"), true));
    }

    void addInputCable() {
        runPlanned(actions.addInputCable());
    }

    void addOutputCable() {
        runPlanned(actions.addOutputCable());
    }

    /** New ids for a copy (the drop planner of the canvas). */
    String newId() {
        return IdSupplier.random().next();
    }

    // ---- saving ----

    /**
     * Saves the panel: refused (with the violations shown and the first offending item selected) while the content
     * has violations; short circuits are saved and reported as a warning. The validation runs off the FX thread unless
     * the analysis of this content is cached already.
     *
     * @param onSaved called on the FX thread after a successful save (may be null)
     * @param onFailed called after a refusal or a failure (may be null)
     */
    void save(PanelsModel panels, Consumer<StoredPanel> onSaved, Runnable onFailed) {
        validated(content -> panels.saveContent(panelId, content, (SaveResult result) -> {
            saving.set(false);
            session.markSaved(content);
            stored = result.panel();
            syncFlags();
            int n = result.shortCircuits().size();
            say(n > 0 ? messages.get("panels.view.savedWithShortCircuits", "n", n) : messages.get("panels.view.saved"),
                    n > 0);
            if (onSaved != null) {
                onSaved.accept(result.panel());
            }
        }, failure -> failed(failure, onFailed)), onFailed);
    }

    /**
     * "Save as": checks the current content like a save (refused with the violations shown), then lets
     * {@code onValid} create the copy; the content is the editor's current one, unsaved edits included. The saving
     * flag is released before {@code onValid} runs. An edit made while the check ran is not dropped: the content is
     * checked again, so {@code onValid} always gets exactly the content the editor holds.
     */
    void saveAs(Consumer<PanelContent> onValid) {
        validated(content -> {
            saving.set(false);
            if (content != session.content()) {
                saveAs(onValid);
                return;
            }
            onValid.accept(content);
        }, null);
    }

    /**
     * Validates the current content (off the FX thread unless its analysis is cached) and calls {@code onValid} on the
     * FX thread with the saving flag set (the caller clears it); a refusal selects the first offending item.
     */
    private void validated(Consumer<PanelContent> onValid, Runnable onFailed) {
        if (session.readOnly() || saving.get()) {
            return;
        }
        PanelContent content = session.content();
        saving.set(true);
        Analysis known = analysisCache.get(content);
        if (known != null) {
            checked(content, known, onValid, onFailed);
            return;
        }
        background.run(() -> Analysis.of(content), found -> {
            remember(found);
            checked(content, found, onValid, onFailed);
        }, failure -> failed(failure, onFailed));
    }

    private void checked(PanelContent content, Analysis found, Consumer<PanelContent> onValid, Runnable onFailed) {
        if (!found.violations().isEmpty()) {
            saving.set(false);
            if (content == session.content()) {
                analysis.set(found);
                found.violations().stream().map(v -> ViolationItems.resolve(content, v.path()))
                        .flatMap(Optional::stream).findFirst().ifPresent(selection::set);
            }
            say(messages.get("editor.saveRefused"), true);
            if (onFailed != null) {
                onFailed.run();
            }
            return;
        }
        onValid.accept(content);
    }

    private void failed(Throwable failure, Runnable onFailed) {
        saving.set(false);
        say(StoreErrors.describe(messages, failure), true);
        if (onFailed != null) {
            onFailed.run();
        }
    }

    /** Makes the wires of a short-circuit group stand out and selects the first one. */
    void focusGroup(List<String> wireIds) {
        if (wireIds.isEmpty()) {
            return;
        }
        selection.set(new ItemRef(ItemRef.Kind.WIRE, wireIds.get(0)));
        // the selection listener clears the focus when it moves elsewhere: set it after selecting
        focusedWires.set(Set.copyOf(wireIds));
    }

    /** Cable-wire selection counts as its cable for highlighting and the properties panel. */
    Map<String, String> cableOfWire() {
        Map<String, String> map = new HashMap<>();
        PanelContent c = session.content();
        c.inputCables().forEach(cable -> cable.wires().forEach(w -> map.put(w.id(), cable.id())));
        c.outputCables().forEach(cable -> cable.wires().forEach(w -> map.put(w.id(), cable.id())));
        return map;
    }
}
