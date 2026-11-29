package app.electrical.core.format;

import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.electrical.core.format.PanelFormatException.Kind;
import app.electrical.core.model.Accessory;
import app.electrical.core.model.AccessoryPhases;
import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.Ats;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.Bend;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.ContactSide;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.Device;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.OutputLoad;
import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelMetadata;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Phases;
import app.electrical.core.model.Pole;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Rail;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import app.electrical.core.support.Panels;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PanelCodecTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** A panel with every element kind, every endpoint kind, both rows, a coloured busbar and bends. */
    private static Panel richPanel() {
        Device breaker = new Device(id(10), 0, 2, "Q1", "C16", false, DeviceStyle.BREAKER, true,
                List.of(new Pole(false), new Pole(true)));
        Device contactor = new Device(id(11), 2, 2, "K1", "", true, DeviceStyle.CONTACTOR, false,
                List.of(new Pole(false), new Pole(false)));
        Device relay = new Device(id(12), 4, 2, "", "VR", false, DeviceStyle.VOLTAGE_RELAY, true,
                List.of(new Pole(false), new Pole(true)));
        Ats ats1 = new Ats(id(13), 6, 2, "ATS", "AB", false, AtsState.OFF, Phases.ONE);
        Ats ats3 = new Ats(id(14), 8, 4, "ATS3", "", true, AtsState.B, Phases.THREE);
        Accessory spd = new Accessory(id(15), 12, 4, "SPD", "", false, AccessoryType.SPD, AccessoryPhases.THREE);
        Accessory socket = new Accessory(id(16), 16, 3, "", "", false, AccessoryType.SOCKET, AccessoryPhases.NONE);
        Accessory lamp = new Accessory(id(17), 19, 1, "", "", true, AccessoryType.LAMP, AccessoryPhases.ONE);
        TerminalBlock railBlock = new TerminalBlock(id(700), 20, 1, 12, ItemColour.GREEN_YELLOW, "PE");
        Busbar busbar = new Busbar(id(50), BusbarType.L3N, ItemColour.RED, id(10), 2);
        Busbar plain = new Busbar(id(51), BusbarType.L, ItemColour.DEFAULT, id(12), 2);
        Rail rail = new Rail(id(1), 1505, List.of(breaker, contactor, relay, ats1, ats3, spd, socket, lamp),
                List.of(railBlock), List.of(busbar, plain));
        Rail second = new Rail(id(2), 1200, List.of(), List.of(), List.of());

        List<Wire> wires = List.of(
                new Wire(id(100), WireColour.BROWN, CrossSection.MM2_1, new Endpoint.CableWireRef(id(1)),
                        new Endpoint.PoleTerminal(id(10), 0, PoleSide.INPUT), List.of()),
                new Wire(id(101), WireColour.BLUE, CrossSection.MM2_1_5,
                        new Endpoint.PoleTerminal(id(10), 1, PoleSide.OUTPUT),
                        new Endpoint.BlockTerminal(id(700), 3, ContactSide.RIGHT),
                        List.of(new Bend(0, 0), new Bend(1234, 99_999), new Bend(999_999, 5))),
                new Wire(id(102), WireColour.GREEN_YELLOW, CrossSection.MM2_4,
                        new Endpoint.PoleTerminal(id(11), 1, PoleSide.COIL),
                        new Endpoint.BlockTerminal(id(701), 1, ContactSide.TOP), List.of()),
                new Wire(id(103), WireColour.GREY, CrossSection.MM2_6, new Endpoint.BusbarFeed(id(50), 3),
                        new Endpoint.CableWireRef(id(2)), List.of()),
                new Wire(id(104), WireColour.RED, CrossSection.MM2_2_5, new Endpoint.PoleTerminal(id(14), 7,
                        PoleSide.INPUT), new Endpoint.BlockTerminal(id(702), 0, ContactSide.BOTTOM), List.of()),
                new Wire(id(105), WireColour.BLACK, CrossSection.MM2_2_5, new Endpoint.BusbarFeed(id(51), 0),
                        new Endpoint.CableWireRef(id(3)), List.of()));
        PanelContent content = new PanelContent(48, CableSide.LEFT, CableSide.RIGHT,
                List.of(new InputCable(id(900), "In", 4000, 5000, 250,
                        List.of(new CableWire(id(1), WireColour.BROWN), new CableWire(id(2), WireColour.BLACK)))),
                List.of(new OutputCable(id(910), "Out", "Kitchen", OutputLoad.LIGHTING,
                        List.of(new CableWire(id(3), WireColour.BLUE)))),
                List.of(new TerminalBlock(id(701), 0, 1, 2, ItemColour.DEFAULT, "N")),
                List.of(new TerminalBlock(id(702), 46, 2, 4, ItemColour.GREY, "")),
                List.of(rail, second), wires);
        return new Panel(Panels.PANEL_ID, "Щит № 1 😀", content);
    }

    private static final Instant CREATED = Instant.parse("2026-11-29T10:15:30Z");
    private static final Instant UPDATED = Instant.parse("2026-11-30T08:00:01Z");

    private static StoredPanel stored(Panel panel) {
        return new StoredPanel(panel, PanelMetadata.created(CREATED).updatedAt(UPDATED));
    }

    private static StoredPanel richStored() {
        return stored(richPanel());
    }

    private static List<JsonNode> numbers(JsonNode node) {
        List<JsonNode> found = new java.util.ArrayList<>();
        if (node.isNumber()) {
            found.add(node);
        }
        node.forEach(child -> found.addAll(numbers(child)));
        return found;
    }

    private static ObjectNode written(StoredPanel panel) throws IOException {
        return (ObjectNode) JSON.readTree(PanelCodec.write(panel));
    }

    private static String modified(Consumer<ObjectNode> edit) throws IOException {
        ObjectNode root = written(richStored());
        edit.accept(root);
        return JSON.writeValueAsString(root);
    }

    private static PanelFormatException failure(String json) {
        return org.assertj.core.api.Assertions.catchThrowableOfType(PanelFormatException.class,
                () -> PanelCodec.read(json));
    }

    @Test
    void roundTripPreservesARichPanel() throws Exception {
        Panel panel = richPanel();

        Panel read = PanelCodec.read(PanelCodec.write(stored(panel))).panel();

        assertThat(read).isEqualTo(panel);
    }

    @Test
    void roundTripPreservesTheMetadata() throws Exception {
        StoredPanel active = richStored();
        StoredPanel trashed = new StoredPanel(active.panel(),
                active.metadata().trashed(Instant.parse("2026-12-01T00:00:00Z")));

        assertThat(PanelCodec.read(PanelCodec.write(active)).metadata()).isEqualTo(active.metadata());
        assertThat(PanelCodec.read(PanelCodec.write(trashed)).metadata().trashedAt())
                .contains(Instant.parse("2026-12-01T00:00:00Z"));
    }

    @Test
    void anActivePanelHasNoTrashedAtProperty() throws Exception {
        ObjectNode root = written(richStored());

        assertThat(root.get("createdAt").asText()).isEqualTo("2026-11-29T10:15:30Z");
        assertThat(root.get("updatedAt").asText()).isEqualTo("2026-11-30T08:00:01Z");
        assertThat(root.has("trashedAt")).isFalse();
    }

    @Test
    void theTimestampsAreRequired() throws Exception {
        assertThat(failure(modified(root -> root.remove("createdAt"))).getMessage()).contains("$.createdAt");
        assertThat(failure(modified(root -> root.remove("updatedAt"))).getMessage()).contains("$.updatedAt");
    }

    @Test
    void aBadTimestampIsRejected() throws Exception {
        assertThat(failure(modified(root -> root.put("createdAt", "yesterday"))).kind())
                .isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(failure(modified(root -> root.put("updatedAt", "2026-11-30T08:00:01.5Z"))).getMessage())
                .contains("whole-second");
        assertThat(failure(modified(root -> root.put("trashedAt", 5))).kind()).isEqualTo(Kind.INVALID_STRUCTURE);
    }

    @Test
    void roundTripThroughStreamsKeepsNonAsciiNames() throws Exception {
        Panel panel = richPanel();
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        PanelCodec.write(stored(panel), out);
        Panel read = PanelCodec.read(new ByteArrayInputStream(out.toByteArray())).panel();

        assertThat(read).isEqualTo(panel);
        assertThat(new String(out.toByteArray(), StandardCharsets.UTF_8)).contains("Щит №");
    }

    @Test
    void writingTwiceGivesTheSameDocument() {
        assertThat(PanelCodec.write(richStored())).isEqualTo(PanelCodec.write(richStored()));
    }

    @Test
    void roundTripOfTheReadPanelIsStable() throws Exception {
        String first = PanelCodec.write(richStored());

        assertThat(PanelCodec.write(PanelCodec.read(first))).isEqualTo(first);
    }

    @Test
    void documentCarriesTheFormatVersionIdNameAndKinds() throws Exception {
        ObjectNode root = written(richStored());

        assertThat(root.get("formatVersion").asInt()).isEqualTo(1);
        assertThat(PanelCodec.FORMAT_VERSION).isEqualTo(1);
        assertThat(root.get("id").asText()).isEqualTo(Panels.PANEL_ID);
        assertThat(root.get("name").asText()).startsWith("Щит");
        assertThat(root.at("/content/layoutVersion").isMissingNode()).isTrue();
        JsonNode elements = root.at("/content/rails/0/elements");
        assertThat(elements).extracting(e -> e.get("kind").asText())
                .containsExactly("device", "device", "device", "ats", "ats", "accessory", "accessory", "accessory");
        assertThat(root.at("/content/wires")).extracting(w -> w.at("/start/kind").asText())
                .containsExactly("cableWire", "pole", "pole", "busbar", "pole", "busbar");
        assertThat(root.at("/content/wires/1/end/kind").asText()).isEqualTo("terminal");
    }

    @Test
    void defaultColourIsWrittenAsNullAndAnExplicitGreyAsGrey() throws Exception {
        ObjectNode root = written(richStored());

        assertThat(root.at("/content/rails/0/busbars/1/colour").isNull()).isTrue();
        assertThat(root.at("/content/bottomTerminalRow/0/colour").asText()).isEqualTo("grey");
        Panel read = PanelCodec.read(PanelCodec.write(richStored())).panel();
        assertThat(read.content().terminalRow().get(0).colour()).isEqualTo(ItemColour.DEFAULT);
        assertThat(read.content().bottomTerminalRow().get(0).colour()).isEqualTo(ItemColour.GREY);
    }

    @Test
    void socketPhasesAreWrittenAsNullAndReadAsNoPhases() throws Exception {
        ObjectNode root = written(richStored());

        assertThat(root.at("/content/rails/0/elements/6/phases").isNull()).isTrue();
        Accessory socket = (Accessory) PanelCodec.read(PanelCodec.write(richStored())).panel()
                .content().rails().get(0).elements().get(6);
        assertThat(socket.phases()).isEqualTo(AccessoryPhases.NONE);
    }

    @Test
    void bendsAreWrittenAsIntegerTenths() throws Exception {
        ObjectNode root = written(richStored());

        assertThat(root.at("/content/wires/1/bends/1/x").isIntegralNumber()).isTrue();
        assertThat(root.at("/content/wires/1/bends/1/x").asInt()).isEqualTo(1234);
    }

    @Test
    void storedNumbersAreIntegersAtTheDocumentedScales() throws Exception {
        ObjectNode root = written(richStored());

        assertThat(root.at("/content/inputCables/0/voltageTenths").asInt()).isEqualTo(4000);
        assertThat(root.at("/content/inputCables/0/frequencyHundredths").asInt()).isEqualTo(5000);
        assertThat(root.at("/content/inputCables/0/crossSectionHundredths").asInt()).isEqualTo(250);
        assertThat(root.at("/content/rails/0/spacingTenths").asInt()).isEqualTo(1505);
        assertThat(numbers(root)).isNotEmpty().allSatisfy(n -> assertThat(n.isIntegralNumber()).isTrue());
    }

    @Test
    void phasesAreWrittenAsOneOrThree() throws Exception {
        ObjectNode root = written(richStored());

        assertThat(root.at("/content/rails/0/elements/3/phases").asInt()).isEqualTo(1);
        assertThat(root.at("/content/rails/0/elements/4/phases").asInt()).isEqualTo(3);
        assertThat(root.at("/content/rails/0/elements/5/phases").asInt()).isEqualTo(3);
        assertThat(root.at("/content/rails/0/elements/7/phases").asInt()).isEqualTo(1);
    }

    // ---- unknown properties ----

    @Test
    void anUnknownTopLevelPropertyIsRejectedWithItsPath() throws Exception {
        PanelFormatException e = failure(modified(root -> root.put("futureField", 1)));

        assertThat(e.kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(e).hasMessageContaining("$.futureField").hasMessageContaining("unknown property");
    }

    @Test
    void anUnknownNestedPropertyIsRejectedWithItsPath() throws Exception {
        assertThat(failure(modified(root -> ((ObjectNode) root.get("content")).put("another", "x")))
                .getMessage()).contains("$.content.another");
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/rails/0/elements/0")).put("x", 1)))
                .getMessage()).contains("$.content.rails[0].elements[0].x");
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/wires/1/start")).put("x", 1)))
                .getMessage()).contains("$.content.wires[1].start.x");
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/wires/1/bends/0")).put("z", 1)))
                .getMessage()).contains("$.content.wires[1].bends[0].z");
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/rails/0/elements/0/poles/0")).put("z", 1)))
                .getMessage()).contains("poles[0].z");
    }

    @Test
    void aFieldOfAnotherElementKindIsAnUnknownProperty() throws Exception {
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/rails/0/elements/3")).put("on", true)))
                .kind()).isEqualTo(Kind.INVALID_STRUCTURE);
    }

    @Test
    void theRemovedLayoutVersionIsAnUnknownProperty() throws Exception {
        PanelFormatException e = failure(modified(root -> ((ObjectNode) root.get("content")).put("layoutVersion", 2)));

        assertThat(e.kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(e).hasMessageContaining("layoutVersion");
    }

    // ---- numbers ----

    @ParameterizedTest
    @ValueSource(strings = {"230.5", "1e2", "1E400", "-1e400", "99999999999999999999", "4000.0"})
    void aNumberThatIsNotAnIntegerInRangeIsRejected(String number) throws Exception {
        String json = PanelCodec.write(richStored()).replace("\"voltageTenths\" : 4000", "\"voltageTenths\" : " + number);

        PanelFormatException e = failure(json);

        assertThat(e.kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(e).hasMessageContaining("$.content.inputCables[0].voltageTenths");
    }

    @Test
    void aHugeNumberOnAScaledFieldIsRejectedNotStoredAsInfinity() throws Exception {
        String json = PanelCodec.write(richStored()).replace("\"spacingTenths\" : 1505", "\"spacingTenths\" : 1e400");

        assertThat(failure(json).kind()).isEqualTo(Kind.INVALID_STRUCTURE);
    }

    @Test
    void anOutOfIntRangeButIntegralBendIsRejected() throws Exception {
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/wires/1/bends/0")).put("x", 3_000_000_000L)))
                .kind()).isEqualTo(Kind.INVALID_STRUCTURE);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2, 4, -1})
    void aPhasesValueOtherThanOneOrThreeIsRejected(int phases) throws Exception {
        PanelFormatException ats = failure(modified(root ->
                ((ObjectNode) root.at("/content/rails/0/elements/3")).put("phases", phases)));
        PanelFormatException spd = failure(modified(root ->
                ((ObjectNode) root.at("/content/rails/0/elements/5")).put("phases", phases)));

        assertThat(ats.kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(ats).hasMessageContaining("$.content.rails[0].elements[3].phases");
        assertThat(spd.kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(spd).hasMessageContaining("elements[5].phases");
    }

    @Test
    void aNullAtsPhasesIsRejected() throws Exception {
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/rails/0/elements/3")).putNull("phases")))
                .kind()).isEqualTo(Kind.INVALID_STRUCTURE);
    }

    // ---- id ----

    @Test
    void theIdIsRequiredAndMustBeAString() throws Exception {
        assertThat(failure(modified(root -> root.remove("id"))).getMessage()).contains("$.id");
        assertThat(failure(modified(root -> root.put("id", 5))).kind()).isEqualTo(Kind.INVALID_STRUCTURE);
    }

    @Test
    void aMalformedIdIsReadAndLeftToTheValidator() throws Exception {
        Panel read = PanelCodec.read(modified(root -> root.put("id", "not-a-uuid"))).panel();

        assertThat(read.id()).isEqualTo("not-a-uuid");
    }

    // ---- encoding ----

    @Test
    void anUnpairedSurrogateInANameIsReadForTheValidatorToReport() throws Exception {
        String json = PanelCodec.write(richStored()).replace("Щит № 1 😀", "bad\\ud800name");

        Panel read = PanelCodec.read(json).panel();

        assertThat(read.name()).isEqualTo("bad\ud800name");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\\ud800", "\\udc00", "a\\ud800b", "\\udc00\\ud800"})
    void anUnpairedSurrogateInAnyOtherStringIsRejected(String escaped) throws Exception {
        String json = PanelCodec.write(richStored()).replace("\"label\" : \"In\"", "\"label\" : \"" + escaped + "\"");

        PanelFormatException e = failure(json);

        assertThat(e.kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(e).hasMessageContaining("$.content.inputCables[0].label").hasMessageContaining("surrogate");
    }

    @Test
    void aValidSurrogatePairInAnEscapedStringIsAccepted() throws Exception {
        String json = PanelCodec.write(richStored()).replace("\"label\" : \"In\"", "\"label\" : \"\\ud83d\\ude00\"");

        assertThat(PanelCodec.read(json).panel().content().inputCables().get(0).label()).isEqualTo("😀");
    }

    @Test
    void writingANameWithAnUnpairedSurrogateFailsInsteadOfReplacingIt() {
        Panel panel = new Panel(Panels.PANEL_ID, "bad\ud800name", richPanel().content());
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        assertThatThrownBy(() -> PanelCodec.write(stored(panel))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PanelCodec.write(stored(panel), out)).isInstanceOf(IllegalArgumentException.class);
        assertThat(out.size()).isZero();
    }

    @Test
    void writingALabelWithAnUnpairedSurrogateFailsToo() {
        PanelContent content = Panels.withCables(richPanel().content(), List.of(new InputCable(id(900), "x\udc00", 2300,
                5000, 400, List.of(new CableWire(id(1), WireColour.BROWN)))), List.of());

        assertThatThrownBy(() -> PanelCodec.write(stored(new Panel(Panels.PANEL_ID, "ok", content))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void writtenBytesAreUtf8WithoutReplacementCharacters() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        PanelCodec.write(richStored(), out);

        String text = new String(out.toByteArray(), StandardCharsets.UTF_8);
        assertThat(text).contains("Щит № 1 😀").doesNotContain("�").doesNotContain("?");
    }

    // ---- failures ----

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "{", "{\"formatVersion\": 1,", "not json", "{\"a\": }", "[1, 2"})
    void malformedJsonIsRejected(String json) {
        assertThat(failure(json).kind()).isEqualTo(Kind.MALFORMED_JSON);
    }

    @Test
    void trailingTokensAreRejected() throws Exception {
        String json = PanelCodec.write(richStored()) + " {}";

        assertThat(failure(json).kind()).isEqualTo(Kind.MALFORMED_JSON);
    }

    @Test
    void duplicateKeysAreRejected() {
        assertThat(failure("{\"formatVersion\": 1, \"formatVersion\": 1}").kind()).isEqualTo(Kind.MALFORMED_JSON);
    }

    @Test
    void missingFormatVersionIsRejected() throws Exception {
        PanelFormatException e = failure(modified(root -> root.remove("formatVersion")));

        assertThat(e.kind()).isEqualTo(Kind.UNSUPPORTED_VERSION);
        assertThat(e).hasMessageContaining("formatVersion");
    }

    @Test
    void nullFormatVersionIsRejected() throws Exception {
        assertThat(failure(modified(root -> root.putNull("formatVersion"))).kind())
                .isEqualTo(Kind.UNSUPPORTED_VERSION);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void anOlderOrInvalidFormatVersionIsUnsupported(int version) throws Exception {
        PanelFormatException e = failure(modified(root -> root.put("formatVersion", version)));

        assertThat(e.kind()).isEqualTo(Kind.UNSUPPORTED_VERSION);
        assertThat(e).hasMessageContaining(String.valueOf(version));
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 99})
    void aNewerFormatVersionIsReportedAsCreatedByANewerVersion(int version) throws Exception {
        PanelFormatException e = failure(modified(root -> root.put("formatVersion", version)));

        assertThat(e.kind()).isEqualTo(Kind.NEWER_VERSION);
        assertThat(e).hasMessageContaining("newer version").hasMessageContaining(String.valueOf(version));
    }

    @Test
    void aHugeFormatVersionIsNewerNotAnOverflow() {
        assertThat(failure("{\"formatVersion\": 99999999999999999999}").kind()).isEqualTo(Kind.NEWER_VERSION);
        assertThat(failure("{\"formatVersion\": -99999999999999999999}").kind()).isEqualTo(Kind.UNSUPPORTED_VERSION);
    }

    @Test
    void nonIntegerFormatVersionIsRejected() throws Exception {
        assertThat(failure(modified(root -> root.put("formatVersion", "1"))).kind())
                .isEqualTo(Kind.UNSUPPORTED_VERSION);
        assertThat(failure(modified(root -> root.put("formatVersion", 1.5))).kind())
                .isEqualTo(Kind.UNSUPPORTED_VERSION);
    }

    @Test
    void aDocumentThatIsNotAnObjectIsRejected() {
        assertThat(failure("[1]").kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(failure("\"x\"").kind()).isEqualTo(Kind.INVALID_STRUCTURE);
    }

    @Test
    void missingTopLevelFieldIsRejectedWithItsPath() throws Exception {
        PanelFormatException e = failure(modified(root -> root.remove("name")));

        assertThat(e.kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(e).hasMessageContaining("$.name");
    }

    @Test
    void missingContentFieldIsRejectedWithItsPath() throws Exception {
        PanelFormatException e = failure(modified(root -> ((ObjectNode) root.get("content")).remove("rails")));

        assertThat(e.kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(e).hasMessageContaining("$.content.rails");
    }

    @Test
    void missingFieldInANestedElementIsRejectedWithItsIndexPath() throws Exception {
        PanelFormatException e = failure(modified(root ->
                ((ObjectNode) root.at("/content/rails/0/elements/1")).remove("poles")));

        assertThat(e.kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(e).hasMessageContaining("$.content.rails[0].elements[1].poles");
    }

    @Test
    void unknownEnumValueIsRejected() throws Exception {
        PanelFormatException e = failure(modified(root ->
                ((ObjectNode) root.get("content")).put("inputCableSide", "middle")));

        assertThat(e.kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(e).hasMessageContaining("middle").hasMessageContaining("inputCableSide");
    }

    @Test
    void unknownDeviceStyleAndColourAreRejected() throws Exception {
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/rails/0/elements/0"))
                .put("style", "toaster"))).kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/inputCables/0/wires/0"))
                .put("colour", "purple"))).kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/rails/0/busbars/0"))
                .put("colour", "purple"))).kind()).isEqualTo(Kind.INVALID_STRUCTURE);
    }

    @Test
    void unknownElementKindIsRejected() throws Exception {
        PanelFormatException e = failure(modified(root ->
                ((ObjectNode) root.at("/content/rails/0/elements/0")).put("kind", "gizmo")));

        assertThat(e.kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(e).hasMessageContaining("gizmo");
    }

    @Test
    void unknownEndpointKindIsRejected() throws Exception {
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/wires/0/start"))
                .put("kind", "magic"))).kind()).isEqualTo(Kind.INVALID_STRUCTURE);
    }

    @Test
    void wrongFieldTypesAreRejected() throws Exception {
        assertThat(failure(modified(root -> ((ObjectNode) root.get("content")).put("railWidthModules", "48")))
                .kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(failure(modified(root -> ((ObjectNode) root.get("content")).put("railWidthModules", 48.5)))
                .kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/rails/0/elements/0"))
                .put("on", "yes"))).kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(failure(modified(root -> root.put("name", 5))).kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(failure(modified(root -> ((ObjectNode) root.get("content")).put("wires", "none"))).kind())
                .isEqualTo(Kind.INVALID_STRUCTURE);
    }

    @Test
    void nullInAPlaceOfARequiredValueIsRejected() throws Exception {
        assertThat(failure(modified(root -> root.putNull("name"))).kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/rails/0/elements/0")).putNull("poles")))
                .kind()).isEqualTo(Kind.INVALID_STRUCTURE);
    }

    @Test
    void readFromAStreamReportsFailuresTheSameWay() {
        byte[] bytes = "{\"formatVersion\": 7}".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> PanelCodec.read(new ByteArrayInputStream(bytes)))
                .isInstanceOfSatisfying(PanelFormatException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.NEWER_VERSION));
        assertThatThrownBy(() -> PanelCodec.read(new ByteArrayInputStream("{".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOfSatisfying(PanelFormatException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.MALFORMED_JSON));
    }
}
