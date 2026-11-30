package app.electrical.app.editor;

import static app.electrical.app.testing.Fx.onFx;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.Background;
import app.electrical.app.i18n.Messages;
import app.electrical.app.testing.Sample;
import app.electrical.core.editor.EditorSession;
import app.electrical.core.editor.ItemRef;
import app.electrical.core.geometry.SchematicPalette;
import app.electrical.core.model.Accessory;
import app.electrical.core.model.AccessoryPhases;
import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.Ats;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.ContactSide;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.Device;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Element;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.OutputLoad;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Phases;
import app.electrical.core.model.Pole;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Rail;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/**
 * The property forms of the editor, headless: each form applies one valid commit and refuses an invalid entry with
 * {@code editor.rejection.invalid}; decimals accept a comma and a dot in both languages; variant changes report the
 * wires they removed.
 */
@ExtendWith(ApplicationExtension.class)
class PropertiesFormsTest {

    private static String id(int n) {
        return String.format("00000000-0000-4000-8000-%012d", n);
    }

    private static final String IN_CABLE = id(900);
    private static final String OUT_CABLE = id(901);
    private static final String CABLE_WIRE_1 = id(910);
    private static final String CABLE_WIRE_2 = id(911);
    private static final String OUT_WIRE = id(912);
    private static final String D1 = id(201);
    private static final String D2 = id(202);
    private static final String D3 = id(203);
    private static final String ATS = id(210);
    private static final String SPD = id(220);
    private static final String RAIL_BLOCK = id(230);
    private static final String ROW_BLOCK = id(231);
    private static final String BUSBAR = id(240);
    private static final String WIRE_BUSBAR_N = id(301);
    private static final String WIRE_ATS_L2 = id(302);
    private static final String WIRE_SPD_L2 = id(303);
    private static final String WIRE_BLOCK_3 = id(304);

    private final Messages messages = new Messages();
    private final Background background = new Background();

    @Start
    void start(Stage stage) {
        // the FX toolkit only
    }

    @AfterEach
    void close() {
        background.shutdown();
    }

    private static Device breaker(String id, int offset) {
        return new Device(id, offset, 2, "", "", false, DeviceStyle.BREAKER, true,
                List.of(new Pole(false), new Pole(false)));
    }

    private static Wire wire(String id, Endpoint start, Endpoint end) {
        return new Wire(id, WireColour.BROWN, CrossSection.MM2_2_5, start, end, List.of());
    }

    /**
     * Three breakers (an LN busbar over the first two), a 3-phase ATS, a 3-phase SPD, a rail block with 3 contacts and
     * a row block, one input and one output cable, and one wire on each terminal a variant change may remove.
     */
    private static PanelContent content() {
        List<Element> elements = List.of(breaker(D1, 0), breaker(D2, 2), breaker(D3, 4),
                new Ats(ATS, 6, 4, "", "", false, AtsState.A, Phases.THREE),
                new Accessory(SPD, 10, 4, "", "", false, AccessoryType.SPD, AccessoryPhases.THREE));
        Rail rail = new Rail(id(5001), 1500, elements,
                List.of(new TerminalBlock(RAIL_BLOCK, 14, 1, 3, ItemColour.DEFAULT, "")),
                List.of(new Busbar(BUSBAR, BusbarType.LN, ItemColour.DEFAULT, D1, 2)));
        InputCable input = new InputCable(IN_CABLE, "", 2300, 5000, 400,
                List.of(new CableWire(CABLE_WIRE_1, WireColour.BROWN), new CableWire(CABLE_WIRE_2, WireColour.BLUE)));
        OutputCable output = new OutputCable(OUT_CABLE, "", "", OutputLoad.SOCKET,
                List.of(new CableWire(OUT_WIRE, WireColour.BROWN)));
        List<Wire> wires = List.of(
                wire(WIRE_BUSBAR_N, new Endpoint.CableWireRef(CABLE_WIRE_2), new Endpoint.BusbarFeed(BUSBAR, 1)),
                wire(WIRE_ATS_L2, new Endpoint.CableWireRef(CABLE_WIRE_1),
                        new Endpoint.PoleTerminal(ATS, 4, PoleSide.INPUT)),
                wire(WIRE_SPD_L2, new Endpoint.CableWireRef(CABLE_WIRE_2),
                        new Endpoint.PoleTerminal(SPD, 1, PoleSide.INPUT)),
                wire(WIRE_BLOCK_3, new Endpoint.CableWireRef(CABLE_WIRE_1),
                        new Endpoint.BlockTerminal(RAIL_BLOCK, 2, ContactSide.LEFT)));
        return new PanelContent(60, CableSide.TOP, CableSide.BOTTOM, List.of(input), List.of(output),
                List.of(new TerminalBlock(ROW_BLOCK, 0, 2, 4, ItemColour.DEFAULT, "")), List.of(), List.of(rail),
                wires);
    }

    /** A model and its properties panel with one item selected. */
    private final class Forms {
        final EditorModel model;
        final PropertiesPanel panel;

        Forms(FxRobot robot, Locale locale, ItemRef selected) {
            messages.setLocale(locale);
            PanelContent content = content();
            EditorModel[] holder = new EditorModel[1];
            PropertiesPanel[] shown = new PropertiesPanel[1];
            onFx(robot, () -> {
                EditorModel.Analysis analysis = EditorModel.Analysis.of(content);
                holder[0] = new EditorModel(messages, background, Sample.stored("P", content),
                        new EditorSession(content, false), analysis,
                        EditorModel.snapshotOf(messages.texts(), content, analysis.shortCircuitWires(),
                                SchematicPalette.LIGHT));
                shown[0] = new PropertiesPanel(holder[0]);
                holder[0].select(selected);
            });
            model = holder[0];
            panel = shown[0];
        }

        private List<Node> nodes() {
            List<Node> found = new ArrayList<>();
            collect(panel.getContent(), found);
            return found;
        }

        private void collect(Node node, List<Node> into) {
            into.add(node);
            if (node instanceof Parent parent) {
                parent.getChildrenUnmodifiable().forEach(child -> collect(child, into));
            }
        }

        private String titleOf(Node node) {
            return ((Label) ((Parent) node).getChildrenUnmodifiable().get(0)).getText();
        }

        /** Types {@code text} into the field with this label and commits it (Enter). */
        void enter(FxRobot robot, String label, String text) {
            CommitField field = nodes().stream().filter(n -> n instanceof CommitField && titleOf(n).equals(label))
                    .map(CommitField.class::cast).findFirst()
                    .orElseThrow(() -> new AssertionError("no field " + label));
            TextField input = (TextField) field.getChildren().get(1);
            onFx(robot, () -> {
                input.setText(text);
                input.fireEvent(new ActionEvent());
            });
        }

        /** Picks a value in the select with this label. */
        @SuppressWarnings("unchecked")
        <T> void pick(FxRobot robot, String label, T value) {
            Choice<T> choice = (Choice<T>) nodes().stream()
                    .filter(n -> n instanceof Choice<?> && titleOf(n).equals(label)).findFirst()
                    .orElseThrow(() -> new AssertionError("no select " + label));
            ComboBox<T> box = (ComboBox<T>) choice.getChildren().get(1);
            onFx(robot, () -> box.setValue(value));
        }

        String shownIn(String label) {
            CommitField field = nodes().stream().filter(n -> n instanceof CommitField && titleOf(n).equals(label))
                    .map(CommitField.class::cast).findFirst().orElseThrow();
            return ((TextField) field.getChildren().get(1)).getText();
        }

        String notice() {
            return model.noticeProperty().get() == null ? null : model.noticeProperty().get().text();
        }

        void assertRefusedAsInvalid(PanelContent before) {
            assertThat(notice()).isEqualTo(messages.get("editor.rejection.invalid"));
            assertThat(model.noticeProperty().get().error()).isTrue();
            assertThat(model.content()).as("an invalid entry changes nothing").isSameAs(before);
            assertThat(model.canUndoProperty().get()).isFalse();
        }
    }

    private static ItemRef ref(ItemRef.Kind kind, String id) {
        return new ItemRef(kind, id);
    }

    private InputCable inputCable(Forms forms) {
        return forms.model.content().inputCables().get(0);
    }

    // ---- input cable ----

    @Test
    void aCableMarkCommitsAsOneUndoableEdit(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.UK, ref(ItemRef.Kind.INPUT_CABLE, IN_CABLE));

        forms.enter(robot, messages.get("props.cable.mark"), "Ввід");

        assertThat(inputCable(forms).label()).isEqualTo("Ввід");
        assertThat(forms.model.canUndoProperty().get()).isTrue();
    }

    @ParameterizedTest(name = "{0}: voltage {1} -> {2} tenths")
    @CsvSource({"uk,'230,5',2305", "uk,230.5,2305", "en,'230,5',2305", "en,230.5,2305", "uk,400,4000", "en,400,4000"})
    void voltageAcceptsACommaAndADotInBothLanguages(String language, String text, int tenths, FxRobot robot) {
        Forms forms = new Forms(robot, Locale.forLanguageTag(language), ref(ItemRef.Kind.INPUT_CABLE, IN_CABLE));

        forms.enter(robot, messages.get("props.cable.voltage"), text);

        assertThat(inputCable(forms).voltageTenths()).isEqualTo(tenths);
    }

    @ParameterizedTest(name = "{0}: cross-section {1} -> {2} hundredths")
    @CsvSource({"uk,'2,5',250", "uk,2.5,250", "en,'2,5',250", "en,2.5,250", "en,'0,75',75", "uk,6,600"})
    void crossSectionAcceptsACommaAndADotInBothLanguages(String language, String text, int hundredths, FxRobot robot) {
        Forms forms = new Forms(robot, Locale.forLanguageTag(language), ref(ItemRef.Kind.INPUT_CABLE, IN_CABLE));

        forms.enter(robot, messages.get("props.cable.crossSection"), text);

        assertThat(inputCable(forms).crossSectionHundredths()).isEqualTo(hundredths);
    }

    @ParameterizedTest(name = "{0}: frequency {1} -> {2} hundredths")
    @CsvSource({"uk,'49,95',4995", "en,49.95,4995", "en,'60',6000"})
    void frequencyAcceptsACommaAndADotInBothLanguages(String language, String text, int hundredths, FxRobot robot) {
        Forms forms = new Forms(robot, Locale.forLanguageTag(language), ref(ItemRef.Kind.INPUT_CABLE, IN_CABLE));

        forms.enter(robot, messages.get("props.cable.frequency"), text);

        assertThat(inputCable(forms).frequencyHundredths()).isEqualTo(hundredths);
    }

    @ParameterizedTest(name = "{0}: \"{1}\" is refused in {2}")
    @CsvSource({"voltage,abc,uk", "voltage,'',en", "voltage,'2,3,4',uk", "crossSection,x,en", "crossSection,2.555,uk",
            "frequency,50 Hz,en"})
    void anUnparseableNumberIsRefusedAsInvalid(String field, String text, String language, FxRobot robot) {
        Forms forms = new Forms(robot, Locale.forLanguageTag(language), ref(ItemRef.Kind.INPUT_CABLE, IN_CABLE));
        PanelContent before = forms.model.content();

        forms.enter(robot, messages.get("props.cable." + field), text);

        forms.assertRefusedAsInvalid(before);
        assertThat(forms.shownIn(messages.get("props.cable." + field))).as("the field shows the model value again")
                .isNotEqualTo(text);
    }

    @Test
    void aNumberOutOfTheCommandRangeIsRejectedAndTheCableStays(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.EN, ref(ItemRef.Kind.INPUT_CABLE, IN_CABLE));
        PanelContent before = forms.model.content();

        forms.enter(robot, messages.get("props.cable.voltage"), "0");

        assertThat(forms.model.content()).isSameAs(before);
        assertThat(forms.model.noticeProperty().get().error()).isTrue();
        assertThat(forms.model.canUndoProperty().get()).isFalse();
    }

    // ---- output cable ----

    @Test
    void anOutputCableCommitsItsDescriptionAndLoad(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.EN, ref(ItemRef.Kind.OUTPUT_CABLE, OUT_CABLE));

        forms.enter(robot, messages.get("props.cable.description"), "Kitchen sockets");
        forms.pick(robot, messages.get("props.cable.load"), OutputLoad.LIGHTING);

        OutputCable cable = forms.model.content().outputCables().get(0);
        assertThat(cable.description()).isEqualTo("Kitchen sockets");
        assertThat(cable.load()).isEqualTo(OutputLoad.LIGHTING);
    }

    @Test
    void anOutputCableDescriptionOverTheLimitIsRefused(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.EN, ref(ItemRef.Kind.OUTPUT_CABLE, OUT_CABLE));
        PanelContent before = forms.model.content();

        forms.enter(robot, messages.get("props.cable.description"), "x".repeat(256));

        assertThat(forms.model.content()).isSameAs(before);
        assertThat(forms.model.noticeProperty().get().error()).isTrue();
    }

    // ---- busbar ----

    @Test
    void aBusbarCountCommitsAndAnInvalidCountIsRefused(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.UK, ref(ItemRef.Kind.BUSBAR, BUSBAR));
        PanelContent before = forms.model.content();
        forms.enter(robot, messages.get("props.busbar.count"), "two");
        forms.assertRefusedAsInvalid(before);

        forms.enter(robot, messages.get("props.busbar.count"), "3");

        assertThat(forms.model.content().rails().get(0).busbars().get(0).count()).isEqualTo(3);
        assertThat(forms.model.canUndoProperty().get()).isTrue();
    }

    @Test
    void aBusbarColourIsPicked(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.EN, ref(ItemRef.Kind.BUSBAR, BUSBAR));

        forms.pick(robot, messages.get("props.colour"), ItemColour.RED);

        assertThat(forms.model.content().rails().get(0).busbars().get(0).colour()).isEqualTo(ItemColour.RED);
    }

    @Test
    void changingABusbarToThreePhaseReportsTheRemovedNeutralWireAndTheRephasing(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.EN, ref(ItemRef.Kind.BUSBAR, BUSBAR));

        forms.pick(robot, messages.get("props.busbar.type"), BusbarType.L3);

        assertThat(forms.model.content().rails().get(0).busbars().get(0).type()).isEqualTo(BusbarType.L3);
        assertThat(forms.model.content().wires()).extracting(Wire::id).doesNotContain(WIRE_BUSBAR_N)
                .contains(WIRE_ATS_L2);
        assertThat(forms.notice()).isEqualTo(
                EditorTexts.removedWires(messages, 1) + " " + messages.get("editor.busbarRephased"));
        assertThat(forms.model.noticeProperty().get().error()).isFalse();
    }

    @Test
    void changingABusbarToSinglePhaseReportsTheRemovedWireWithoutTheRephasingNote(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.UK, ref(ItemRef.Kind.BUSBAR, BUSBAR));

        forms.pick(robot, messages.get("props.busbar.type"), BusbarType.L);

        assertThat(forms.model.content().wires()).extracting(Wire::id).doesNotContain(WIRE_BUSBAR_N);
        assertThat(forms.notice()).isEqualTo(EditorTexts.removedWires(messages, 1));
    }

    @Test
    void aBusbarTypeChangeWithoutAttachedWiresOnlyNotesTheRephasing(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.EN, ref(ItemRef.Kind.BUSBAR, BUSBAR));
        forms.pick(robot, messages.get("props.busbar.type"), BusbarType.L);
        // the N wire is gone now: LN is not needed again, an L -> L3 change removes nothing
        forms.pick(robot, messages.get("props.busbar.type"), BusbarType.L3);

        assertThat(forms.notice()).isEqualTo(messages.get("editor.busbarRephased"));
    }

    // ---- ATS ----

    @Test
    void anAtsCommitsLabelWidthAndState(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.EN, ref(ItemRef.Kind.ELEMENT, ATS));

        forms.enter(robot, messages.get("props.name"), "ATS-1");
        forms.enter(robot, messages.get("props.element.width"), "3");
        forms.pick(robot, messages.get("props.ats.state"), AtsState.B);

        Ats ats = (Ats) forms.model.content().rails().get(0).elements().get(3);
        assertThat(ats.label()).isEqualTo("ATS-1");
        assertThat(ats.widthModules()).isEqualTo(3);
        assertThat(ats.state()).isEqualTo(AtsState.B);
    }

    @Test
    void anAtsWidthThatIsNotANumberIsRefusedAsInvalid(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.UK, ref(ItemRef.Kind.ELEMENT, ATS));
        PanelContent before = forms.model.content();

        forms.enter(robot, messages.get("props.element.width"), "wide");

        forms.assertRefusedAsInvalid(before);
    }

    @Test
    void anAtsWidthBelowTheMinimumIsRejected(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.EN, ref(ItemRef.Kind.ELEMENT, ATS));
        PanelContent before = forms.model.content();

        forms.enter(robot, messages.get("props.element.width"), "1");

        assertThat(forms.model.content()).isSameAs(before);
        assertThat(forms.model.noticeProperty().get().error()).isTrue();
    }

    @Test
    void reducingAnAtsToOnePhaseRemovesTheWiresOnTheVanishedTerminalsAndSaysSo(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.EN, ref(ItemRef.Kind.ELEMENT, ATS));

        forms.pick(robot, messages.get("props.phases"), Phases.ONE);

        Ats ats = (Ats) forms.model.content().rails().get(0).elements().get(3);
        assertThat(ats.phases()).isEqualTo(Phases.ONE);
        assertThat(ats.widthModules()).as("the width is kept").isEqualTo(4);
        assertThat(forms.model.content().wires()).extracting(Wire::id).doesNotContain(WIRE_ATS_L2)
                .contains(WIRE_SPD_L2);
        assertThat(forms.notice()).isEqualTo(EditorTexts.removedWires(messages, 1));
    }

    @Test
    void raisingAnAtsToThreePhasesRemovesNothing(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.UK, ref(ItemRef.Kind.ELEMENT, ATS));
        forms.pick(robot, messages.get("props.phases"), Phases.ONE);
        int wires = forms.model.content().wires().size();

        forms.pick(robot, messages.get("props.phases"), Phases.THREE);

        assertThat(((Ats) forms.model.content().rails().get(0).elements().get(3)).phases()).isEqualTo(Phases.THREE);
        assertThat(forms.model.content().wires()).hasSize(wires);
    }

    // ---- accessory ----

    @Test
    void anAccessoryCommitsLabelMarkingAndWidth(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.EN, ref(ItemRef.Kind.ELEMENT, SPD));

        forms.enter(robot, messages.get("props.name"), "SPD1");
        forms.enter(robot, messages.get("props.marking"), "F1");
        forms.enter(robot, messages.get("props.element.width"), "3");

        Accessory spd = (Accessory) forms.model.content().rails().get(0).elements().get(4);
        assertThat(spd.label()).isEqualTo("SPD1");
        assertThat(spd.marking()).isEqualTo("F1");
        assertThat(spd.widthModules()).isEqualTo(3);
    }

    @Test
    void anAccessoryWidthThatIsNotANumberIsRefusedAsInvalid(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.UK, ref(ItemRef.Kind.ELEMENT, SPD));
        PanelContent before = forms.model.content();

        forms.enter(robot, messages.get("props.element.width"), "5 modules");

        forms.assertRefusedAsInvalid(before);
    }

    @Test
    void reducingAnAccessoryToOnePhaseRemovesTheWireOnL2AndKeepsTheWidth(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.EN, ref(ItemRef.Kind.ELEMENT, SPD));

        forms.pick(robot, messages.get("props.accessory.phases"), Phases.ONE);

        Accessory spd = (Accessory) forms.model.content().rails().get(0).elements().get(4);
        assertThat(spd.phases()).isEqualTo(AccessoryPhases.ONE);
        assertThat(spd.widthModules()).isEqualTo(4);
        assertThat(forms.model.content().wires()).extracting(Wire::id).doesNotContain(WIRE_SPD_L2)
                .contains(WIRE_ATS_L2);
        assertThat(forms.notice()).isEqualTo(EditorTexts.removedWires(messages, 1));
    }

    @Test
    void raisingAnAccessoryToThreePhasesRemovesNothing(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.UK, ref(ItemRef.Kind.ELEMENT, SPD));
        forms.pick(robot, messages.get("props.accessory.phases"), Phases.ONE);
        int wires = forms.model.content().wires().size();

        forms.pick(robot, messages.get("props.accessory.phases"), Phases.THREE);

        assertThat(((Accessory) forms.model.content().rails().get(0).elements().get(4)).phases())
                .isEqualTo(AccessoryPhases.THREE);
        assertThat(forms.model.content().wires()).hasSize(wires);
    }

    // ---- terminal blocks ----

    @Test
    void aRailBlockCommitsItsLabelAndColour(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.EN, ref(ItemRef.Kind.BLOCK, RAIL_BLOCK));

        forms.enter(robot, messages.get("props.name"), "PE");
        forms.pick(robot, messages.get("props.colour"), ItemColour.GREEN_YELLOW);

        TerminalBlock block = forms.model.content().rails().get(0).terminalBlocks().get(0);
        assertThat(block.label()).isEqualTo("PE");
        assertThat(block.colour()).isEqualTo(ItemColour.GREEN_YELLOW);
    }

    @Test
    void aBlockTerminalCountThatIsNotANumberIsRefusedAsInvalid(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.UK, ref(ItemRef.Kind.BLOCK, RAIL_BLOCK));
        PanelContent before = forms.model.content();

        forms.enter(robot, messages.get("props.block.terminalCount"), "many");

        forms.assertRefusedAsInvalid(before);
    }

    @Test
    void aWholeCountWrittenWithADecimalSeparatorIsAcceptedButAFractionIsRefused(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.EN, ref(ItemRef.Kind.BLOCK, RAIL_BLOCK));
        PanelContent before = forms.model.content();
        forms.enter(robot, messages.get("props.block.terminalCount"), "2,5");
        forms.assertRefusedAsInvalid(before);

        forms.enter(robot, messages.get("props.block.terminalCount"), "4,0");

        assertThat(forms.model.content().rails().get(0).terminalBlocks().get(0).terminalCount()).isEqualTo(4);
    }

    @Test
    void reducingARailBlockRemovesTheWireOnTheDroppedContactAndSaysSo(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.UK, ref(ItemRef.Kind.BLOCK, RAIL_BLOCK));

        forms.enter(robot, messages.get("props.block.terminalCount"), "2");

        assertThat(forms.model.content().rails().get(0).terminalBlocks().get(0).terminalCount()).isEqualTo(2);
        assertThat(forms.model.content().wires()).extracting(Wire::id).doesNotContain(WIRE_BLOCK_3)
                .contains(WIRE_BUSBAR_N);
        assertThat(forms.notice()).isEqualTo(EditorTexts.removedWires(messages, 1));
    }

    @Test
    void aRowBlockCountChangeResizesTheBlock(FxRobot robot) {
        Forms forms = new Forms(robot, Messages.EN, ref(ItemRef.Kind.BLOCK, ROW_BLOCK));

        forms.enter(robot, messages.get("props.block.terminalCount"), "6");

        TerminalBlock block = forms.model.content().terminalRow().get(0);
        assertThat(block.terminalCount()).isEqualTo(6);
        assertThat(block.widthModules()).as("width = ceil(contacts / 2)").isEqualTo(3);
    }

    // ---- FormKit number entry ----

    @ParameterizedTest(name = "scaled(\"{0}\", {1}) = {2}")
    @CsvSource({"'2,5',2,250", "2.5,2,250", "'  230,5 ',1,2305", "230.5,1,2305", "7,1,70", "'0,05',2,5", "-1.5,1,-15"})
    void scaledReadsACommaOrADotAsAFixedScaleInteger(String text, int scale, int expected, FxRobot robot) {
        Forms forms = new Forms(robot, Messages.UK, ref(ItemRef.Kind.INPUT_CABLE, IN_CABLE));

        OptionalInt result = FormKit.scaled(forms.model, text, scale);

        assertThat(result).hasValue(expected);
        assertThat(forms.notice()).as("a valid entry says nothing").isNull();
    }

    @ParameterizedTest(name = "scaled(\"{0}\", {1}) is refused")
    @CsvSource({"abc,2", "'',1", "2.555,2", "'1,2,3',1", "99999999999,1", "NaN,1", "1e400,1"})
    void scaledRefusesWhatIsNotARepresentableNumberAndSaysInvalid(String text, int scale, FxRobot robot) {
        Forms forms = new Forms(robot, Messages.EN, ref(ItemRef.Kind.INPUT_CABLE, IN_CABLE));

        OptionalInt result = FormKit.scaled(forms.model, text, scale);

        assertThat(result).isEmpty();
        assertThat(forms.notice()).isEqualTo(messages.get("editor.rejection.invalid"));
    }

    @ParameterizedTest(name = "integer(\"{0}\") = {1}")
    @CsvSource({"7,7", "'  12 ',12", "'3,0',3", "3.0,3", "-4,-4"})
    void integerReadsAWholeNumber(String text, int expected, FxRobot robot) {
        Forms forms = new Forms(robot, Messages.EN, ref(ItemRef.Kind.INPUT_CABLE, IN_CABLE));

        assertThat(FormKit.integer(forms.model, text)).hasValue(expected);
        assertThat(forms.notice()).isNull();
    }

    @ParameterizedTest(name = "integer(\"{0}\") is refused")
    @CsvSource({"abc", "'7,5'", "7.5", "''", "99999999999"})
    void integerRefusesAFractionOrANonNumberAndSaysInvalid(String text, FxRobot robot) {
        Forms forms = new Forms(robot, Messages.UK, ref(ItemRef.Kind.INPUT_CABLE, IN_CABLE));

        assertThat(FormKit.integer(forms.model, text)).isEmpty();
        assertThat(forms.notice()).isEqualTo(messages.get("editor.rejection.invalid"));
    }

    @Test
    void decimalShowsAFixedScaleIntegerWithoutTrailingZeros() {
        assertThat(FormKit.decimal(2300, 1)).isEqualTo("230");
        assertThat(FormKit.decimal(2305, 1)).isEqualTo("230.5");
        assertThat(FormKit.decimal(250, 2)).isEqualTo("2.5");
    }
}
