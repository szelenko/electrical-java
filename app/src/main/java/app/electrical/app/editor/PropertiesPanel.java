package app.electrical.app.editor;

import app.electrical.app.i18n.Messages;
import app.electrical.core.editor.BlockCommands;
import app.electrical.core.editor.BlockPatch;
import app.electrical.core.editor.BusbarCommands;
import app.electrical.core.editor.BusbarIssues;
import app.electrical.core.editor.Busbars;
import app.electrical.core.editor.CableCommands;
import app.electrical.core.editor.CommandResult;
import app.electrical.core.editor.ContentIndex;
import app.electrical.core.editor.ElementCommands;
import app.electrical.core.editor.ElementPatch;
import app.electrical.core.editor.InputCablePatch;
import app.electrical.core.editor.ItemRef;
import app.electrical.core.editor.Placement;
import app.electrical.core.editor.RailCommands;
import app.electrical.core.editor.Rejection;
import app.electrical.core.editor.WireCommands;
import app.electrical.core.model.Accessory;
import app.electrical.core.model.AccessoryPhases;
import app.electrical.core.model.Ats;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.Device;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.Limits;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.OutputLoad;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Phases;
import app.electrical.core.model.Rail;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import app.electrical.core.summary.Describer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * The properties of the selection (the web {@code PropertiesPanel}): one form per item kind, the panel properties when
 * nothing is selected. A form is built once per selected item and refreshed in place when the content changes, so the
 * focus of a field survives its own commit.
 */
final class PropertiesPanel extends ScrollPane {

    /** A form of one selected item. */
    private abstract static class Form {
        final VBox node = new VBox(8);

        Form() {
            node.setPadding(new Insets(8));
        }

        abstract void refresh(PanelContent content);

        void flush() {
        }
    }

    private final EditorModel model;
    private final Messages m;
    private Form form;
    private String formKey = "";

    PropertiesPanel(EditorModel model) {
        this.model = model;
        this.m = model.messages();
        setFitToWidth(true);
        setMinWidth(260);
        setPrefWidth(280);
        getStyleClass().add("properties");
        setId("properties");
        model.selectionProperty().addListener(o -> rebuild());
        model.snapshotProperty().addListener((o, was, now) -> {
            if (form != null) {
                form.refresh(now.content());
            }
        });
        rebuild();
    }

    private void rebuild() {
        ItemRef target = target();
        String key = target == null ? "panel" : target.kind() + ":" + target.id();
        if (key.equals(formKey) && form != null) {
            return;
        }
        if (form != null) {
            // a pending edit of an item that was deleted meanwhile is dropped without a message
            model.quietly(form::flush);
        }
        formKey = key;
        form = target == null ? new PanelForm() : create(target);
        if (form == null) {
            form = new PanelForm();
        }
        form.refresh(model.content());
        setContent(form.node);
    }

    /** A selected cable wire is edited through its cable. */
    private ItemRef target() {
        ItemRef sel = model.selectionProperty().get();
        if (sel == null || sel.kind() != ItemRef.Kind.CABLE_WIRE) {
            return sel;
        }
        String cableId = model.cableOfWire().get(sel.id());
        if (cableId == null) {
            return null;
        }
        boolean input = model.content().inputCables().stream().anyMatch(c -> c.id().equals(cableId));
        return new ItemRef(input ? ItemRef.Kind.INPUT_CABLE : ItemRef.Kind.OUTPUT_CABLE, cableId);
    }

    private Form create(ItemRef ref) {
        ContentIndex index = ContentIndex.of(model.content());
        return switch (ref.kind()) {
            case RAIL -> new RailForm(ref.id());
            case ELEMENT -> index.element(ref.id()).map(found -> switch (found.item()) {
                case Device d -> (Form) new DeviceForm(ref.id());
                case Ats a -> new AtsForm(ref.id());
                case Accessory a -> new AccessoryForm(ref.id());
            }).orElse(null);
            case BLOCK -> new BlockForm(ref.id());
            case BUSBAR -> new BusbarForm(ref.id());
            case INPUT_CABLE, OUTPUT_CABLE -> new CableForm(ref.id(), ref.kind() == ItemRef.Kind.INPUT_CABLE);
            case WIRE -> new WireForm(ref.id());
            case CABLE_WIRE -> null;
        };
    }

    // ---- helpers ----

    private Label title(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("title-4");
        label.setWrapText(true);
        return label;
    }

    private String colourName(WireColour colour) {
        return m.get("domain.colour." + colour.code());
    }

    private String itemColourName(ItemColour colour) {
        return colour.wireColour().map(this::colourName).orElseGet(() -> m.get("domain.colour.default"));
    }

    private Button deleteButton(String key) {
        Button button = FormKit.button(m.get(key), model::deleteSelected);
        button.getStyleClass().add("danger");
        button.disableProperty().set(model.readOnly());
        return button;
    }

    private CommitField text(String label, int max, Consumer<String> commit) {
        CommitField field = new CommitField(label, max, commit);
        field.guardFocusLoss(model::quietly);
        field.lock(model.readOnly());
        return field;
    }

    private void numeric(String text, IntConsumer then) {
        FormKit.integer(model, text).ifPresent(then);
    }

    // ---- panel ----

    private final class PanelForm extends Form {
        private final CommitField width = text(m.get("props.panel.railWidth"), 0, v -> numeric(v,
                n -> model.run(RailCommands.setRailWidth(n), "editor.history.changeRailWidth")));
        private final Choice<CableSide> input = new Choice<>(m.get("props.panel.inputSide"),
                Arrays.asList(CableSide.values()), s -> m.get("props.panel.side." + s.code()),
                s -> model.run(CableCommands.setCableSides(Optional.of(s), Optional.empty()),
                        "editor.history.changeCableSides"));
        private final Choice<CableSide> output = new Choice<>(m.get("props.panel.outputSide"),
                Arrays.asList(CableSide.values()), s -> m.get("props.panel.side." + s.code()),
                s -> model.run(CableCommands.setCableSides(Optional.empty(), Optional.of(s)),
                        "editor.history.changeCableSides"));

        PanelForm() {
            input.lock(model.readOnly());
            output.lock(model.readOnly());
            node.getChildren().addAll(title(m.get("props.panel.title")), width, input, output,
                    FormKit.hint(m.get("props.panel.hintWidth")), FormKit.hint(m.get("props.panel.hintSelect")));
        }

        @Override
        void refresh(PanelContent c) {
            width.set(String.valueOf(c.railWidthModules()));
            input.set(c.inputCableSide());
            output.set(c.outputCableSide());
        }

        @Override
        void flush() {
            width.flush();
        }
    }

    // ---- rail ----

    private final class RailForm extends Form {
        private final String id;
        private final Label heading = title("");
        private final CommitField width = text(m.get("props.panel.railWidth"), 0, v -> numeric(v,
                n -> model.run(RailCommands.setRailWidth(n), "editor.history.changeRailWidth")));
        private final CommitField spacing = text(m.get("props.rail.spacing"), 0, v -> FormKit.scaled(model, v,
                Limits.SCALE_SPACING).ifPresent(n -> model.run(RailCommands.setRailSpacing(id(), n),
                        "editor.history.changeRailSpacing")));

        RailForm(String id) {
            this.id = id;
            node.getChildren().addAll(heading, width, spacing, FormKit.hint(m.get("props.rail.hint")),
                    deleteButton("props.rail.delete"));
        }

        private String id() {
            return id;
        }

        @Override
        void refresh(PanelContent c) {
            ContentIndex.of(c).rail(id).ifPresent(found -> {
                heading.setText(m.get("props.rail.title", "n", found.railIndex() + 1));
                width.set(String.valueOf(c.railWidthModules()));
                spacing.set(FormKit.decimal(found.item().spacingTenths(), Limits.SCALE_SPACING));
            });
        }

        @Override
        void flush() {
            width.flush();
            spacing.flush();
        }
    }

    // ---- device ----

    private final class DeviceForm extends Form {
        private final String id;
        private final Choice<DeviceStyle> style;
        private final CommitField label = text(m.get("props.name"), Limits.MAX_LABEL_LENGTH, v -> patch(
                ElementPatch.none().withLabel(v), "editor.history.changeElementLabel"));
        private final CommitField marking = text(m.get("props.marking"), Limits.MAX_MARKING_LENGTH, v -> patch(
                ElementPatch.none().withMarking(v), "editor.history.changeMarking"));
        private final CommitField width = text(m.get("props.element.width"), 0, v -> numeric(v,
                n -> patch(ElementPatch.none().withWidth(n), "editor.history.changeElementWidth")));
        private final CommitField poles = text(m.get("props.element.poleCount"), 0, v -> numeric(v,
                n -> patch(ElementPatch.none().withPoleCount(n), "editor.history.changePoleCount")));
        private final FormKit.Check on = new FormKit.Check(m.get("props.element.on"), v -> patch(
                ElementPatch.none().withOn(v), "editor.history.toggleElement"));
        private final FormKit.Check swapped = new FormKit.Check(m.get("props.element.swapped"), v -> patch(
                ElementPatch.none().withSidesSwapped(v), "editor.history.swapSides"));
        private final VBox transit = new VBox(4);
        private final List<FormKit.Check> transitChecks = new ArrayList<>();
        private Rail rail;
        private Device device;

        DeviceForm(String id) {
            this.id = id;
            style = new Choice<>(m.get("props.element.style"), Arrays.asList(DeviceStyle.values()),
                    s -> m.get("domain.deviceStyle." + s.code()), this::styleProblem,
                    s -> patch(ElementPatch.none().withStyle(s), "editor.history.changeElementStyle"));
            style.lock(model.readOnly());
            on.setDisable(model.readOnly());
            swapped.setDisable(model.readOnly());
            Label legend = new Label(m.get("props.element.transit"));
            node.getChildren().addAll(title(m.get("props.element.title")), style, label, marking, width, poles, on,
                    swapped, legend, transit, deleteButton("props.element.delete"));
        }

        private Optional<String> styleProblem(DeviceStyle s) {
            if (rail == null || device == null) {
                return Optional.empty();
            }
            return Placement.styleChangeProblem(rail, device, s).map(problem -> m.get(
                    problem == Rejection.TOO_NARROW_FOR_COIL ? "editor.reason.styleNarrow"
                            : "editor.reason.styleUnderBusbar"));
        }

        private void patch(ElementPatch patch, String historyLabel) {
            model.run(ElementCommands.updateElement(id, patch), historyLabel);
        }

        @Override
        void refresh(PanelContent c) {
            ContentIndex.of(c).element(id).ifPresent(found -> {
                if (!(found.item() instanceof Device d)) {
                    return;
                }
                rail = found.rail();
                device = d;
                style.set(d.style());
                style.refreshItems();
                style.set(d.style());
                label.set(d.label());
                marking.set(d.marking());
                width.set(String.valueOf(d.widthModules()));
                poles.set(String.valueOf(d.poles().size()));
                on.set(d.on());
                swapped.set(d.sidesSwapped());
                if (transitChecks.size() != d.poles().size()) {
                    transit.getChildren().clear();
                    transitChecks.clear();
                    for (int i = 0; i < d.poles().size(); i++) {
                        int pole = i;
                        FormKit.Check check = new FormKit.Check(m.get("props.element.pole", "n", i + 1),
                                v -> model.run(ElementCommands.setPoleTransit(id, pole, v), "editor.history.transitPole"));
                        check.setDisable(model.readOnly());
                        transitChecks.add(check);
                        transit.getChildren().add(check);
                    }
                }
                for (int i = 0; i < transitChecks.size(); i++) {
                    transitChecks.get(i).set(d.poles().get(i).transit());
                }
            });
        }

        @Override
        void flush() {
            label.flush();
            marking.flush();
            width.flush();
            poles.flush();
        }
    }

    // ---- ATS ----

    private final class AtsForm extends Form {
        private final String id;
        private final CommitField label = text(m.get("props.name"), Limits.MAX_LABEL_LENGTH, v -> patch(
                ElementPatch.none().withLabel(v), "editor.history.changeAtsLabel"));
        private final CommitField marking = text(m.get("props.marking"), Limits.MAX_MARKING_LENGTH, v -> patch(
                ElementPatch.none().withMarking(v), "editor.history.changeMarking"));
        private final CommitField width = text(m.get("props.element.width"), 0, v -> numeric(v,
                n -> patch(ElementPatch.none().withWidth(n), "editor.history.changeAtsWidth")));
        private final Choice<AtsState> state = new Choice<>(m.get("props.ats.state"),
                Arrays.asList(AtsState.values()), s -> m.get("domain.ats.state." + s.code()),
                s -> patch(ElementPatch.none().withState(s), "editor.history.changeAtsState"));
        private final Choice<Phases> phases = new Choice<>(m.get("props.phases"), Arrays.asList(Phases.values()),
                p -> m.get("props.phaseOption", "n", p.count()),
                p -> patch(ElementPatch.none().withPhases(p), "editor.history.changeAtsPhases"));
        private final FormKit.Check swapped = new FormKit.Check(m.get("props.ats.swapped"), v -> patch(
                ElementPatch.none().withSidesSwapped(v), "editor.history.swapAtsSides"));
        private final Label hint = FormKit.hint("");

        AtsForm(String id) {
            this.id = id;
            state.lock(model.readOnly());
            phases.lock(model.readOnly());
            swapped.setDisable(model.readOnly());
            node.getChildren().addAll(title(m.get("props.ats.title")), label, marking, width, state, phases, swapped,
                    hint, deleteButton("props.ats.delete"));
        }

        private void patch(ElementPatch patch, String historyLabel) {
            model.run(ElementCommands.updateElement(id, patch), historyLabel);
        }

        @Override
        void refresh(PanelContent c) {
            ContentIndex.of(c).element(id).ifPresent(found -> {
                if (found.item() instanceof Ats a) {
                    label.set(a.label());
                    marking.set(a.marking());
                    width.set(String.valueOf(a.widthModules()));
                    state.set(a.state());
                    phases.set(a.phases());
                    swapped.set(a.sidesSwapped());
                    hint.setText(m.get(a.phases() == Phases.THREE ? "props.ats.hint3" : "props.ats.hint"));
                }
            });
        }

        @Override
        void flush() {
            label.flush();
            marking.flush();
            width.flush();
        }
    }

    // ---- accessory ----

    private final class AccessoryForm extends Form {
        private final String id;
        private final Label type = new Label();
        private final Choice<Phases> phases = new Choice<>(m.get("props.accessory.phases"),
                Arrays.asList(Phases.values()), p -> m.get("props.accessory.phaseOption", "n", p.count()),
                p -> patch(ElementPatch.none().withPhases(p), "editor.history.changeAccessoryPhases"));
        private final CommitField label = text(m.get("props.name"), Limits.MAX_LABEL_LENGTH, v -> patch(
                ElementPatch.none().withLabel(v), "editor.history.changeAccessoryLabel"));
        private final CommitField marking = text(m.get("props.marking"), Limits.MAX_MARKING_LENGTH, v -> patch(
                ElementPatch.none().withMarking(v), "editor.history.changeMarking"));
        private final CommitField width = text(m.get("props.element.width"), 0, v -> numeric(v,
                n -> patch(ElementPatch.none().withWidth(n), "editor.history.changeAccessoryWidth")));
        private final FormKit.Check swapped = new FormKit.Check(m.get("props.accessory.swapped"), v -> patch(
                ElementPatch.none().withSidesSwapped(v), "editor.history.swapAccessorySides"));

        AccessoryForm(String id) {
            this.id = id;
            phases.lock(model.readOnly());
            swapped.setDisable(model.readOnly());
            node.getChildren().addAll(title(m.get("props.accessory.title")), type, phases, label, marking, width,
                    swapped, FormKit.hint(m.get("props.accessory.hint")), deleteButton("props.accessory.delete"));
        }

        private void patch(ElementPatch patch, String historyLabel) {
            model.run(ElementCommands.updateElement(id, patch), historyLabel);
        }

        @Override
        void refresh(PanelContent c) {
            ContentIndex.of(c).element(id).ifPresent(found -> {
                if (found.item() instanceof Accessory a) {
                    type.setText(m.get("props.accessory.type") + ": " + m.get("domain.accessory.type." + a.type().code()));
                    boolean has = a.type().hasPhases();
                    phases.setVisible(has);
                    phases.setManaged(has);
                    phases.set(a.phases() == AccessoryPhases.THREE ? Phases.THREE : Phases.ONE);
                    label.set(a.label());
                    marking.set(a.marking());
                    width.set(String.valueOf(a.widthModules()));
                    swapped.set(a.sidesSwapped());
                }
            });
        }

        @Override
        void flush() {
            label.flush();
            marking.flush();
            width.flush();
        }
    }

    // ---- terminal block ----

    private final class BlockForm extends Form {
        private final String id;
        private final Label heading = title("");
        private final CommitField label = text(m.get("props.name"), Limits.MAX_LABEL_LENGTH, v -> model.run(
                BlockCommands.updateBlock(id(), BlockPatch.none().withLabel(v)), "editor.history.changeBlockLabel"));
        private final Choice<ItemColour> colour = new Choice<>(m.get("props.colour"),
                Arrays.asList(ItemColour.values()), BlockForm.this::colourText,
                c -> model.run(BlockCommands.updateBlock(id(), BlockPatch.none().withColour(c)),
                        "editor.history.changeBlockColour"));
        private final CommitField count = text(m.get("props.block.terminalCount"), 0, v -> numeric(v,
                n -> model.run(BlockCommands.updateBlock(id(), BlockPatch.none().withTerminalCount(n)),
                        "editor.history.changeTerminalCount")));
        private final Label widthHint = FormKit.hint("");
        private final Label rowHint = FormKit.hint("");
        private final Button move = FormKit.button("", () -> model.run(BlockCommands.moveBlockToOtherRow(id()),
                "editor.history.moveBlockRow"));
        private final Button delete = deleteButton("props.block.deleteRail");
        private boolean row;

        BlockForm(String id) {
            this.id = id;
            colour.lock(model.readOnly());
            node.getChildren().addAll(heading, label, colour, count, widthHint, rowHint, move, delete);
        }

        private String id() {
            return id;
        }

        private String colourText(ItemColour c) {
            return itemColourName(c);
        }

        @Override
        void refresh(PanelContent c) {
            ContentIndex.of(c).block(id).ifPresent(found -> {
                TerminalBlock block = found.block();
                row = found.rail().isEmpty();
                heading.setText(m.get(row ? "props.block.titleRow" : "props.block.titleRail"));
                label.set(block.label());
                colour.set(block.colour());
                count.set(String.valueOf(block.terminalCount()));
                widthHint.setText(row ? m.get("props.block.rowWidth", "n", block.widthModules())
                        : m.get("props.block.railWidth"));
                rowHint.setVisible(row);
                rowHint.setManaged(row);
                move.setVisible(row);
                move.setManaged(row);
                move.setDisable(model.readOnly() || model.translucentProperty().get());
                if (row) {
                    Row r = found.row().orElse(Row.TOP);
                    rowHint.setText(m.get("domain.rowTitle." + r.code()));
                    move.setText(m.get(r == Row.TOP ? "props.block.moveToBottom" : "props.block.moveToTop"));
                }
                delete.setText(m.get(row ? "props.block.deleteRow" : "props.block.deleteRail"));
            });
        }

        @Override
        void flush() {
            label.flush();
            count.flush();
        }
    }

    // ---- busbar ----

    private final class BusbarForm extends Form {
        private final String id;
        private final Choice<BusbarType> type = new Choice<>(m.get("props.busbar.type"),
                Arrays.asList(BusbarType.values()), Describer::busbarTypeName, this::pickType);
        private final Choice<ItemColour> colour = new Choice<>(m.get("props.colour"),
                Arrays.asList(ItemColour.values()), PropertiesPanel.this::itemColourName,
                c -> model.run(BusbarCommands.updateBusbar(id(), BusbarCommands.BusbarPatch.none().withColour(c)),
                        "editor.history.changeBusbarColour"));
        private final CommitField count = text(m.get("props.busbar.count"), 0, v -> numeric(v,
                n -> model.run(BusbarCommands.updateBusbar(id(), BusbarCommands.BusbarPatch.none().withCount(n)),
                        "editor.history.changeBusbarLength")));
        private final Label hint = FormKit.hint("");
        private final Label hintLn = FormKit.hint(m.get("props.busbar.hintLN"));
        private final Label hint3 = FormKit.hint(m.get("props.busbar.hint3P"));
        private final Label warning = new Label();
        private final Label issues = new Label();

        BusbarForm(String id) {
            this.id = id;
            type.lock(model.readOnly());
            colour.lock(model.readOnly());
            warning.setWrapText(true);
            warning.getStyleClass().add("warning-text");
            issues.setWrapText(true);
            issues.getStyleClass().add("error-text");
            node.getChildren().addAll(title(m.get("props.busbar.title")), type, colour, count, hint, hintLn, hint3,
                    warning, issues, deleteButton("props.busbar.delete"));
        }

        private String id() {
            return id;
        }

        private void pickType(BusbarType picked) {
            CommandResult result = model.run(BusbarCommands.updateBusbar(id,
                    BusbarCommands.BusbarPatch.none().withType(picked)), "editor.history.changeBusbarType");
            // to or from a three-phase type the covered poles may be re-phased: say so (with the removed wires)
            if (result instanceof CommandResult.Applied applied && applied.rephasedBusbar()) {
                String removed = applied.removedWires() > 0 ? EditorTexts.removedWires(m, applied.removedWires()) + " " : "";
                model.say(removed + m.get("editor.busbarRephased"), false);
            }
        }

        @Override
        void refresh(PanelContent c) {
            ContentIndex.of(c).busbar(id).ifPresent(found -> {
                Busbar busbar = found.item();
                type.set(busbar.type());
                colour.set(busbar.colour());
                count.set(String.valueOf(busbar.count()));
                int max = Math.max(busbar.count(), Busbars.maxCount(found.rail(), busbar.firstElementId(), id));
                hint.setText(m.get("props.busbar.hint", "max", max));
                hintLn.setVisible(busbar.type() != BusbarType.L);
                hintLn.setManaged(busbar.type() != BusbarType.L);
                hint3.setVisible(busbar.type().rotates());
                hint3.setManaged(busbar.type().rotates());
                int unjoined = BusbarIssues.unjoinedNeutrals(found.rail(), busbar);
                warning.setText(unjoined > 0 ? m.get("props.busbar.neutralUnjoined", "n", unjoined) : "");
                warning.setVisible(unjoined > 0);
                warning.setManaged(unjoined > 0);
                // computed from the content shown, so it never lags behind the analysis
                List<BusbarIssues.Kind> problems = BusbarIssues.live(c).getOrDefault(id, List.of());
                issues.setText(problems.stream().map(k -> "• " + m.get("editor.busbarIssue." + k.key()))
                        .reduce((a, b) -> a + "\n" + b).orElse(""));
                issues.setVisible(!problems.isEmpty());
                issues.setManaged(!problems.isEmpty());
            });
        }

        @Override
        void flush() {
            count.flush();
        }
    }

    // ---- cable ----

    private final class CableForm extends Form {
        private final String id;
        private final boolean input;
        private final Label heading = title("");
        private final CommitField mark = text(m.get("props.cable.mark"), Limits.MAX_CABLE_LABEL_LENGTH, v -> {
            if (CableForm.this.input) {
                model.run(CableCommands.updateInputCable(id(), InputCablePatch.none().withLabel(v)),
                        "editor.history.changeCableLabel");
            } else {
                model.run(CableCommands.updateOutputCable(id(), Optional.empty(), Optional.of(v)),
                        "editor.history.changeCableLabel");
            }
        });
        private final CommitField voltage = text(m.get("props.cable.voltage"), 0, v -> FormKit.scaled(model, v,
                Limits.SCALE_VOLTAGE).ifPresent(n -> model.run(CableCommands.updateInputCable(id(),
                        InputCablePatch.none().withVoltageTenths(n)), "editor.history.changeVoltage")));
        private final CommitField frequency = text(m.get("props.cable.frequency"), 0, v -> FormKit.scaled(model, v,
                Limits.SCALE_FREQUENCY).ifPresent(n -> model.run(CableCommands.updateInputCable(id(),
                        InputCablePatch.none().withFrequencyHundredths(n)), "editor.history.changeFrequency")));
        private final CommitField crossSection = text(m.get("props.cable.crossSection"), 0, v -> FormKit.scaled(model,
                v, Limits.SCALE_CABLE_CROSS_SECTION).ifPresent(n -> model.run(CableCommands.updateInputCable(id(),
                        InputCablePatch.none().withCrossSectionHundredths(n)), "editor.history.changeCableCrossSection")));
        private final CommitField description = text(m.get("props.cable.description"), Limits.MAX_DESCRIPTION_LENGTH,
                v -> model.run(CableCommands.updateOutputCable(id(), Optional.of(v), Optional.empty()),
                        "editor.history.changeCableDescription"));
        private final Choice<OutputLoad> load = new Choice<>(m.get("props.cable.load"),
                Arrays.asList(OutputLoad.values()), l -> m.get("domain.load." + l.code()),
                l -> model.run(CableCommands.setOutputLoad(id(), l), "editor.history.changeOutputLoad"));
        private final VBox wires = new VBox(6);
        private final Button addWire = FormKit.button(m.get("props.cable.addWire"), () -> model.run(
                CableCommands.addCableWire(id(), new CableWire(model.newId(), WireColour.BLUE)),
                "editor.history.addCableWire"));
        private final Button delete = deleteCable();
        private final ReasonHint addWireHint = new ReasonHint(addWire);
        private final ReasonHint deleteHint = new ReasonHint(delete);
        private List<String> wireIds = List.of();
        private final List<Choice<WireColour>> wireChoices = new ArrayList<>();
        private final List<Button> wireDeletes = new ArrayList<>();
        private final List<ReasonHint> wireDeleteHints = new ArrayList<>();

        CableForm(String id, boolean input) {
            this.id = id;
            this.input = input;
            load.lock(model.readOnly());
            addWire.setDisable(model.readOnly());
            Label legend = new Label(m.get("props.cable.wires"));
            node.getChildren().add(heading);
            node.getChildren().add(mark);
            if (input) {
                node.getChildren().addAll(voltage, frequency, crossSection);
            } else {
                node.getChildren().addAll(description, load);
            }
            node.getChildren().addAll(legend, wires, addWireHint, deleteHint);
        }

        private String id() {
            return id;
        }

        private Button deleteCable() {
            Button button = FormKit.button(m.get("props.cable.delete"), () -> model.run(input
                    ? CableCommands.removeInputCable(id) : CableCommands.removeOutputCable(id),
                    input ? "editor.history.removeInputCable" : "editor.history.removeOutputCable"));
            button.getStyleClass().add("danger");
            return button;
        }

        @Override
        void refresh(PanelContent c) {
            List<CableWire> list;
            int index;
            if (input) {
                Optional<InputCable> cable = c.inputCables().stream().filter(x -> x.id().equals(id)).findFirst();
                if (cable.isEmpty()) {
                    return;
                }
                InputCable cab = cable.get();
                list = cab.wires();
                index = c.inputCables().indexOf(cab);
                mark.set(cab.label());
                voltage.set(FormKit.decimal(cab.voltageTenths(), Limits.SCALE_VOLTAGE));
                frequency.set(FormKit.decimal(cab.frequencyHundredths(), Limits.SCALE_FREQUENCY));
                crossSection.set(FormKit.decimal(cab.crossSectionHundredths(), Limits.SCALE_CABLE_CROSS_SECTION));
                delete.setDisable(model.readOnly() || c.inputCables().size() <= 1);
                deleteHint.set(c.inputCables().size() <= 1 ? m.get("props.cable.deleteLastInput") : null);
            } else {
                Optional<OutputCable> cable = c.outputCables().stream().filter(x -> x.id().equals(id)).findFirst();
                if (cable.isEmpty()) {
                    return;
                }
                OutputCable cab = cable.get();
                list = cab.wires();
                index = c.outputCables().indexOf(cab);
                mark.set(cab.label());
                description.set(cab.description());
                load.set(cab.load());
                delete.setDisable(model.readOnly());
            }
            heading.setText(m.get(input ? "props.cable.titleInput" : "props.cable.titleOutput") + " " + (index + 1));
            List<String> ids = list.stream().map(CableWire::id).toList();
            if (!ids.equals(wireIds)) {
                wireIds = ids;
                wires.getChildren().clear();
                wireChoices.clear();
                wireDeletes.clear();
                wireDeleteHints.clear();
                for (int i = 0; i < list.size(); i++) {
                    String wireId = list.get(i).id();
                    int n = i + 1;
                    Choice<WireColour> choice = new Choice<>(m.get("props.cable.wireColour", "n", n),
                            Arrays.asList(WireColour.values()), PropertiesPanel.this::colourName,
                            colourValue -> model.run(CableCommands.setCableWireColour(wireId, colourValue),
                                    "editor.history.changeCableWireColour"));
                    choice.lock(model.readOnly());
                    Button del = FormKit.button(m.get("common.delete"), () -> model.run(
                            CableCommands.removeCableWire(wireId), "editor.history.removeCableWire"));
                    wireChoices.add(choice);
                    ReasonHint delHint = new ReasonHint(del);
                    wireDeletes.add(del);
                    wireDeleteHints.add(delHint);
                    wires.getChildren().add(new HBox(8, choice, delHint));
                }
            }
            for (int i = 0; i < list.size(); i++) {
                wireChoices.get(i).set(list.get(i).colour());
                wireDeletes.get(i).setDisable(model.readOnly() || list.size() <= 1);
                wireDeleteHints.get(i).set(m.get(list.size() <= 1 ? "props.cable.deleteWireLast"
                        : "props.cable.deleteWire"));
            }
            boolean full = list.size() >= Limits.MAX_CABLE_WIRES;
            addWire.setDisable(model.readOnly() || full);
            addWireHint.set(full ? m.get("props.cable.addWireLimit", "max", Limits.MAX_CABLE_WIRES)
                    : m.get("props.cable.addWireTitle"));
        }

        @Override
        void flush() {
            mark.flush();
            if (input) {
                voltage.flush();
                frequency.flush();
                crossSection.flush();
            } else {
                description.flush();
            }
        }
    }

    // ---- wire ----

    private final class WireForm extends Form {
        private final String id;
        private final Label heading = title("");
        private final Label ends = FormKit.hint("");
        private final Label bends = FormKit.hint("");
        private final Choice<WireColour> colour = new Choice<>(m.get("props.colour"),
                Arrays.asList(WireColour.values()), PropertiesPanel.this::colourName,
                c -> model.run(WireCommands.updateWire(id(), Optional.of(c), Optional.empty()),
                        "editor.history.changeWireColour"));
        private final Choice<CrossSection> section = new Choice<>(m.get("props.wire.crossSection"),
                Arrays.asList(CrossSection.values()), CrossSection::code,
                s -> model.run(WireCommands.updateWire(id(), Optional.empty(), Optional.of(s)),
                        "editor.history.changeWireCrossSection"));

        WireForm(String id) {
            this.id = id;
            colour.lock(model.readOnly());
            section.lock(model.readOnly());
            Button reroute = FormKit.button(m.get("props.wire.reroute"), () -> model.run(
                    WireCommands.resetRoute(id()), "editor.history.resetRoute"));
            reroute.setDisable(model.readOnly());
            node.getChildren().addAll(heading, ends, colour, section, bends,
                    new HBox(8, reroute, deleteButton("props.wire.delete")));
        }

        private String id() {
            return id;
        }

        @Override
        void refresh(PanelContent c) {
            for (int i = 0; i < c.wires().size(); i++) {
                Wire wire = c.wires().get(i);
                if (!wire.id().equals(id)) {
                    continue;
                }
                Describer d = new Describer(c, m::get);
                heading.setText(m.get("props.wire.title", "n", i + 1));
                ends.setText(d.describeEndpointOf(wire.start()) + " → " + d.describeEndpointOf(wire.end()));
                colour.set(wire.colour());
                section.set(wire.crossSection());
                bends.setText(m.get("props.wire.hint", "count", wire.bends().size()));
            }
        }
    }
}
