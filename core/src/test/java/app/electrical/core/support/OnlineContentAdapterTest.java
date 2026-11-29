package app.electrical.core.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.electrical.core.model.AccessoryPhases;
import app.electrical.core.model.Accessory;
import app.electrical.core.model.Ats;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Phases;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The test-only adapter must convert what the Java model can hold and refuse (not round) what it cannot. */
class OnlineContentAdapterTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String ID = "00000000-0000-4000-8000-";

    private static String id(int n) {
        return ID + String.format("%012d", n);
    }

    /** An online content with an input cable, a rail with an ATS and an SPD, a bent wire. */
    private static ObjectNode online() throws Exception {
        return (ObjectNode) JSON.readTree("""
                {
                  "railWidthModules": 60, "inputCableSide": "top", "outputCableSide": "bottom", "layoutVersion": 2,
                  "inputCables": [{"id": "%s", "label": "", "voltage": 230, "frequency": 50, "crossSection": 4,
                    "wires": [{"id": "%s", "colour": "brown"}]}],
                  "outputCables": [], "terminalRow": [], "bottomTerminalRow": [],
                  "rails": [{"id": "%s", "spacingMm": 150, "terminalBlocks": [], "busbars": [], "elements": [
                    {"kind": "ats", "id": "%s", "offsetModules": 0, "widthModules": 4, "label": "", "marking": "",
                     "sidesSwapped": false, "state": "A", "phases": 3},
                    {"kind": "accessory", "id": "%s", "offsetModules": 4, "widthModules": 2, "label": "",
                     "marking": "", "sidesSwapped": false, "accessoryType": "spd", "phases": 1}]}],
                  "wires": [{"id": "%s", "colour": "brown", "crossSection": "1.5",
                    "start": {"kind": "cableWire", "cableWireId": "%s"},
                    "end": {"kind": "pole", "elementId": "%s", "poleIndex": 0, "side": "input"},
                    "bends": [{"x": 10.5, "y": 20}]}]
                }
                """.formatted(id(900), id(1), id(10), id(11), id(12), id(100), id(1), id(11)));
    }

    private static PanelContent adapt(Consumer<ObjectNode> edit) throws Exception {
        ObjectNode root = online();
        edit.accept(root);
        return OnlineContentAdapter.toContent(root);
    }

    private static ObjectNode cable(ObjectNode root) {
        return (ObjectNode) root.at("/inputCables/0");
    }

    private static ObjectNode element(ObjectNode root, int index) {
        return (ObjectNode) root.at("/rails/0/elements/" + index);
    }

    // ---- success ----

    @Test
    void aValidOnlineContentIsConverted() throws Exception {
        PanelContent content = OnlineContentAdapter.toContent(online());

        assertThat(content.inputCables().get(0).voltageTenths()).isEqualTo(2300);
        assertThat(content.inputCables().get(0).frequencyHundredths()).isEqualTo(5000);
        assertThat(content.inputCables().get(0).crossSectionHundredths()).isEqualTo(400);
        assertThat(content.rails().get(0).spacingTenths()).isEqualTo(1500);
        assertThat(content.wires().get(0).bends()).extracting(b -> b.x(), b -> b.y()).containsExactly(
                org.assertj.core.groups.Tuple.tuple(105, 200));
        assertThat(((Ats) content.rails().get(0).elements().get(0)).phases()).isEqualTo(Phases.THREE);
        assertThat(((Accessory) content.rails().get(0).elements().get(1)).phases()).isEqualTo(AccessoryPhases.ONE);
    }

    @Test
    void decimalsWithinTheScaleAreConvertedExactly() throws Exception {
        PanelContent content = adapt(root -> {
            cable(root).put("voltage", 230.5).put("frequency", 50.01).put("crossSection", 2.55);
            ((ObjectNode) root.at("/rails/0")).put("spacingMm", 99999.9);
        });

        assertThat(content.inputCables().get(0).voltageTenths()).isEqualTo(2305);
        assertThat(content.inputCables().get(0).frequencyHundredths()).isEqualTo(5001);
        assertThat(content.inputCables().get(0).crossSectionHundredths()).isEqualTo(255);
        assertThat(content.rails().get(0).spacingTenths()).isEqualTo(999_999);
    }

    @Test
    void trailingZerosBeyondTheScaleAreNotMoreDecimals() throws Exception {
        PanelContent content = OnlineContentAdapter.toContent(JSON.readTree(
                JSON.writeValueAsString(online()).replace("\"voltage\":230", "\"voltage\":230.500")));

        assertThat(content.inputCables().get(0).voltageTenths()).isEqualTo(2305);
    }

    @Test
    void anAtsWithoutPhasesIsSinglePhase() throws Exception {
        PanelContent missing = adapt(root -> element(root, 0).remove("phases"));
        PanelContent explicitNull = adapt(root -> element(root, 0).putNull("phases"));

        assertThat(((Ats) missing.rails().get(0).elements().get(0)).phases()).isEqualTo(Phases.ONE);
        assertThat(((Ats) explicitNull.rails().get(0).elements().get(0)).phases()).isEqualTo(Phases.ONE);
    }

    @Test
    void anAccessoryWithoutPhasesHasNone() throws Exception {
        PanelContent content = adapt(root -> element(root, 1).putNull("phases"));

        assertThat(((Accessory) content.rails().get(0).elements().get(1)).phases()).isEqualTo(AccessoryPhases.NONE);
    }

    // ---- unrepresentable decimals ----

    @ParameterizedTest
    @ValueSource(doubles = {230.55, 230.05, 0.01, 1.234})
    void aVoltageWithMoreThanOneDecimalIsUnrepresentable(double voltage) {
        assertThatThrownBy(() -> adapt(root -> cable(root).put("voltage", voltage)))
                .isInstanceOf(UnrepresentableException.class).hasMessageContaining("voltage")
                .hasMessageContaining("more than 1 decimals");
    }

    @ParameterizedTest
    @ValueSource(doubles = {50.005, 50.001, 0.123})
    void aFrequencyWithMoreThanTwoDecimalsIsUnrepresentable(double frequency) {
        assertThatThrownBy(() -> adapt(root -> cable(root).put("frequency", frequency)))
                .isInstanceOf(UnrepresentableException.class).hasMessageContaining("frequency")
                .hasMessageContaining("more than 2 decimals");
    }

    @Test
    void aCrossSectionWithMoreThanTwoDecimalsIsUnrepresentable() {
        assertThatThrownBy(() -> adapt(root -> cable(root).put("crossSection", 2.505)))
                .isInstanceOf(UnrepresentableException.class).hasMessageContaining("crossSection");
    }

    @Test
    void aRailSpacingWithMoreThanOneDecimalIsUnrepresentable() {
        assertThatThrownBy(() -> adapt(root -> ((ObjectNode) root.at("/rails/0")).put("spacingMm", 150.25)))
                .isInstanceOf(UnrepresentableException.class).hasMessageContaining("spacingMm");
    }

    @Test
    void aBendWithMoreThanOneDecimalIsUnrepresentable() {
        assertThatThrownBy(() -> adapt(root -> ((ObjectNode) root.at("/wires/0/bends/0")).put("x", 10.55)))
                .isInstanceOf(UnrepresentableException.class).hasMessageContaining("x");
    }

    @Test
    void aValueTooLargeForTheStoredIntegerIsUnrepresentable() {
        assertThatThrownBy(() -> adapt(root -> cable(root).put("voltage", 1.0e12)))
                .isInstanceOf(UnrepresentableException.class).hasMessageContaining("does not fit");
        assertThatThrownBy(() -> adapt(root -> cable(root).put("voltage", "230")))
                .isInstanceOf(UnrepresentableException.class).hasMessageContaining("not a number");
    }

    // ---- phases not 1 or 3 ----

    @ParameterizedTest
    @ValueSource(ints = {0, 2, 4, 5, -1})
    void anAtsWithPhasesOtherThanOneOrThreeIsUnrepresentable(int phases) {
        assertThatThrownBy(() -> adapt(root -> element(root, 0).put("phases", phases)))
                .isInstanceOf(UnrepresentableException.class)
                .hasMessageContaining("phases " + phases + " is not 1 or 3");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2, 4, 5, -1})
    void anAccessoryWithPhasesOtherThanOneOrThreeIsUnrepresentable(int phases) {
        assertThatThrownBy(() -> adapt(root -> element(root, 1).put("phases", phases)))
                .isInstanceOf(UnrepresentableException.class)
                .hasMessageContaining("phases " + phases + " is not 1 or 3");
    }

    @Test
    void aFractionalPhasesValueIsUnrepresentable() {
        assertThatThrownBy(() -> adapt(root -> element(root, 0).put("phases", 1.5)))
                .isInstanceOf(UnrepresentableException.class).hasMessageContaining("not an integer");
    }

    // ---- other shapes the model cannot hold ----

    @Test
    void anElementWithFieldsOfAnotherKindIsUnrepresentable() {
        assertThatThrownBy(() -> adapt(root -> element(root, 0).put("on", true)))
                .isInstanceOf(UnrepresentableException.class).hasMessageContaining("an ATS must not carry 'on'");
    }

    @Test
    void aMissingRequiredFieldIsUnrepresentable() {
        assertThatThrownBy(() -> adapt(root -> root.remove("railWidthModules")))
                .isInstanceOf(UnrepresentableException.class).hasMessageContaining("railWidthModules");
    }

    @Test
    void anUnknownEnumValueIsUnrepresentable() {
        assertThatThrownBy(() -> adapt(root -> root.put("inputCableSide", "middle")))
                .isInstanceOf(UnrepresentableException.class).hasMessageContaining("middle");
    }

}
