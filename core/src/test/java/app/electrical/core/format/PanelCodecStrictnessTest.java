package app.electrical.core.format;

import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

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
import app.electrical.core.model.Limits;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.OutputLoad;
import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.PanelMetadata;
import app.electrical.core.model.Phases;
import app.electrical.core.model.Pole;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Rail;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import app.electrical.core.support.Panels;
import app.electrical.core.validation.PanelValidator;
import app.electrical.core.validation.Violation;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Strictness of the panel file format: unknown properties at every nesting level, numbers (integers only, scaled
 * fields at their boundaries), phases, unpaired surrogates and the version check.
 */
class PanelCodecStrictnessTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Instant NOW = Instant.parse("2026-03-01T10:15:30Z");
    private static final String RAW = "@@RAW@@";

    /** One object of every kind of the format, all reachable by the pointers below. */
    private static StoredPanel panel() {
        Device device = new Device(id(10), 0, 2, "Q1", "C16", false, DeviceStyle.BREAKER, true,
                List.of(new Pole(false), new Pole(true)));
        Device second = new Device(id(14), 2, 2, "", "", false, DeviceStyle.BREAKER, true, List.of(new Pole(false)));
        Ats ats = new Ats(id(11), 4, 4, "", "", false, AtsState.A, Phases.THREE);
        Accessory spd = new Accessory(id(12), 8, 4, "", "", false, AccessoryType.SPD, AccessoryPhases.THREE);
        Accessory socket = new Accessory(id(13), 12, 3, "", "", false, AccessoryType.SOCKET, AccessoryPhases.NONE);
        Rail rail = new Rail(id(2000), 1500, List.of(device, second, ats, spd, socket),
                List.of(new TerminalBlock(id(700), 20, 1, 4, ItemColour.GREY, "PE")),
                List.of(new Busbar(id(50), BusbarType.LN, ItemColour.RED, id(10), 2)));
        List<Wire> wires = List.of(
                new Wire(id(100), WireColour.BROWN, CrossSection.MM2_1_5, new Endpoint.CableWireRef(id(1)),
                        new Endpoint.PoleTerminal(id(10), 0, PoleSide.INPUT), List.of(new Bend(10, 20))),
                new Wire(id(101), WireColour.BLUE, CrossSection.MM2_4, new Endpoint.BlockTerminal(id(700), 1,
                        ContactSide.LEFT), new Endpoint.BusbarFeed(id(50), 1), List.of()));
        PanelContent content = new PanelContent(60, CableSide.TOP, CableSide.BOTTOM,
                List.of(new InputCable(id(900), "In", 2300, 5000, 400, List.of(new CableWire(id(1), WireColour.BROWN)))),
                List.of(new OutputCable(id(910), "Out", "Kitchen", OutputLoad.SOCKET,
                        List.of(new CableWire(id(2), WireColour.BLUE)))),
                List.of(new TerminalBlock(id(701), 0, 1, 2, ItemColour.DEFAULT, "N")),
                List.of(new TerminalBlock(id(702), 5, 1, 2, ItemColour.DEFAULT, "")),
                List.of(rail), wires);
        return stored(new Panel(Panels.PANEL_ID, "Panel", content));
    }

    private static StoredPanel stored(Panel panel) {
        return new StoredPanel(panel, PanelMetadata.created(NOW));
    }

    private static StoredPanel withContent(UnaryOperator<PanelContent> change) {
        Panel panel = panel().panel();
        return stored(new Panel(panel.id(), panel.name(), change.apply(panel.content())));
    }

    private static ObjectNode tree(StoredPanel panel) throws IOException {
        return (ObjectNode) JSON.readTree(PanelCodec.write(panel));
    }

    private static String modified(Consumer<ObjectNode> edit) throws IOException {
        ObjectNode root = tree(panel());
        edit.accept(root);
        return JSON.writeValueAsString(root);
    }

    /** Puts {@code raw} (a JSON literal such as {@code 1e400}) at {@code pointer} (an existing field). */
    private static String withRaw(String pointer, String raw) throws IOException {
        int slash = pointer.lastIndexOf('/');
        String parent = pointer.substring(0, slash);
        String field = pointer.substring(slash + 1);
        return modified(root -> ((ObjectNode) root.at(parent)).put(field, RAW)).replace("\"" + RAW + "\"", raw);
    }

    private static PanelFormatException failure(String json) {
        return catchThrowableOfType(PanelFormatException.class, () -> PanelCodec.read(json));
    }

    /** {@code /content/rails/0/elements/1} to {@code $.content.rails[0].elements[1]}. */
    private static String pathOf(String pointer) {
        StringBuilder path = new StringBuilder("$");
        for (String part : pointer.split("/")) {
            if (part.isEmpty()) {
                continue;
            }
            path.append(part.chars().allMatch(Character::isDigit) ? "[" + part + "]" : "." + part);
        }
        return path.toString();
    }

    // ---- unknown properties at every level ----

    static Stream<String> objectPointers() {
        return Stream.of("", "/content", "/content/inputCables/0", "/content/inputCables/0/wires/0",
                "/content/outputCables/0", "/content/outputCables/0/wires/0", "/content/terminalRow/0",
                "/content/bottomTerminalRow/0", "/content/rails/0", "/content/rails/0/elements/0",
                "/content/rails/0/elements/0/poles/0", "/content/rails/0/elements/1", "/content/rails/0/elements/2",
                "/content/rails/0/elements/3", "/content/rails/0/elements/4", "/content/rails/0/terminalBlocks/0", "/content/rails/0/busbars/0",
                "/content/wires/0", "/content/wires/0/start", "/content/wires/0/end", "/content/wires/0/bends/0",
                "/content/wires/1/start", "/content/wires/1/end");
    }

    @ParameterizedTest
    @MethodSource("objectPointers")
    void anUnknownPropertyIsRejectedAtEveryLevelWithItsPath(String pointer) throws Exception {
        PanelFormatException e = failure(modified(root -> ((ObjectNode) root.at(pointer)).put("futureField", 1)));

        assertThat(e.kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(e).hasMessageContaining(pathOf(pointer) + ".futureField").hasMessageContaining("unknown property");
    }

    @ParameterizedTest
    @MethodSource("objectPointers")
    void anUnknownPropertyWithAnObjectOrNullValueIsRejectedToo(String pointer) throws Exception {
        assertThat(failure(modified(root -> ((ObjectNode) root.at(pointer)).putObject("futureField"))).kind())
                .isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(failure(modified(root -> ((ObjectNode) root.at(pointer)).putNull("futureField"))).kind())
                .isEqualTo(Kind.INVALID_STRUCTURE);
    }

    @ParameterizedTest
    @MethodSource("objectPointers")
    void aDocumentWithoutUnknownPropertiesIsAccepted(String pointer) throws Exception {
        // the pointer is only a guard that every listed object exists in the written document
        assertThat(tree(panel()).at(pointer).isObject()).isTrue();
        assertThat(PanelCodec.read(PanelCodec.write(panel()))).isEqualTo(panel());
    }

    @Test
    void anUnknownPropertyIsRejectedEvenWhenTheVersionIsNotTheOnlyProblem() throws Exception {
        // a file of the supported version with an unknown property is a structure error, never best-effort
        assertThat(failure(modified(root -> root.put("layoutVersion", 2))).kind()).isEqualTo(Kind.INVALID_STRUCTURE);
    }

    @Test
    void aPropertyOfAnotherElementKindIsUnknownForEachKind() throws Exception {
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/rails/0/elements/0")).put("phases", 1)))
                .kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/rails/0/elements/2")).put("poles", 1)))
                .kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/rails/0/elements/3")).put("state", "A")))
                .kind()).isEqualTo(Kind.INVALID_STRUCTURE);
    }

    @Test
    void aPropertyOfAnotherEndpointKindIsUnknown() throws Exception {
        PanelFormatException e = failure(modified(root ->
                ((ObjectNode) root.at("/content/wires/0/start")).put("busbarId", id(50))));

        assertThat(e.kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(e).hasMessageContaining("$.content.wires[0].start.busbarId");
    }

    // ---- numbers: integers only ----

    static Stream<String> integerPointers() {
        return Stream.of("/content/railWidthModules", "/content/inputCables/0/voltageTenths",
                "/content/inputCables/0/frequencyHundredths", "/content/inputCables/0/crossSectionHundredths",
                "/content/rails/0/spacingTenths", "/content/rails/0/elements/0/offsetModules",
                "/content/rails/0/busbars/0/count", "/content/wires/0/bends/0/x", "/content/wires/0/bends/0/y",
                "/content/wires/0/end/poleIndex", "/content/terminalRow/0/terminalCount");
    }

    static Stream<Arguments> integerFieldsAndBadNumbers() {
        List<String> bad = List.of("1.5", "2300.0", "1e2", "1E400", "-1e400", "-0.0", "2147483648", "-2147483649",
                "99999999999999999999", "\"5\"", "true", "null", "[]", "{}");
        return integerPointers().flatMap(p -> bad.stream().map(b -> Arguments.of(Named.of(p, p), b)));
    }

    @ParameterizedTest(name = "{0} = {1}")
    @MethodSource("integerFieldsAndBadNumbers")
    void aValueThatIsNotAnIntegerInRangeIsRejectedOnEveryNumericField(String pointer, String raw) throws Exception {
        PanelFormatException e = failure(withRaw(pointer, raw));

        assertThat(e.kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(e).hasMessageContaining(pathOf(pointer));
    }

    @ParameterizedTest
    @ValueSource(strings = {"NaN", "Infinity", "-Infinity", "+5", "05", ".5", "0x10"})
    void nonStandardNumberLiteralsAreMalformedJson(String raw) throws Exception {
        assertThat(failure(withRaw("/content/inputCables/0/voltageTenths", raw)).kind())
                .isEqualTo(Kind.MALFORMED_JSON);
    }

    @ParameterizedTest
    @MethodSource("integerPointers")
    void theIntRangeEdgesAreReadAsTheyAre(String pointer) throws Exception {
        // the codec checks the type and the int range only; limits belong to the validator
        assertThat(PanelCodec.read(withRaw(pointer, "2147483647"))).isNotNull();
        assertThat(PanelCodec.read(withRaw(pointer, "-2147483648"))).isNotNull();
        assertThat(PanelCodec.read(withRaw(pointer, "0"))).isNotNull();
    }

    // ---- scaled fields at 0, max, max + 1 ----

    private record Scaled(String name, int max, boolean zeroValid, java.util.function.IntFunction<PanelContent> with) {
        @Override
        public String toString() {
            return name;
        }
    }

    private static PanelContent cable(PanelContent c, int voltage, int frequency, int crossSection) {
        return Panels.withCables(c, List.of(new InputCable(id(900), "In", voltage, frequency, crossSection,
                c.inputCables().get(0).wires())), c.outputCables());
    }

    private static PanelContent spacing(PanelContent c, int spacing) {
        Rail rail = c.rails().get(0);
        return Panels.withRails(c, new Rail(rail.id(), spacing, rail.elements(), rail.terminalBlocks(), rail.busbars()));
    }

    private static PanelContent bend(PanelContent c, int x, int y) {
        Wire w = c.wires().get(0);
        List<Wire> wires = new java.util.ArrayList<>(c.wires());
        wires.set(0, new Wire(w.id(), w.colour(), w.crossSection(), w.start(), w.end(), List.of(new Bend(x, y))));
        return Panels.withWires(c, wires);
    }

    static Stream<Scaled> scaledFields() {
        return Stream.of(
                new Scaled("voltageTenths", Limits.MAX_VOLTAGE_TENTHS, false, v -> cable(panel().panel().content(), v, 5000, 400)),
                new Scaled("frequencyHundredths", Limits.MAX_FREQUENCY_HUNDREDTHS, true, v -> cable(panel().panel().content(), 2300, v, 400)),
                new Scaled("crossSectionHundredths", Limits.MAX_CABLE_CROSS_SECTION_HUNDREDTHS, false, v -> cable(panel().panel().content(), 2300, 5000, v)),
                new Scaled("spacingTenths", Limits.MAX_SPACING_TENTHS, true, v -> spacing(panel().panel().content(), v)),
                new Scaled("bend x and y", Limits.MAX_COORD_U, true, v -> bend(panel().panel().content(), v, v)));
    }

    @ParameterizedTest
    @MethodSource("scaledFields")
    void aScaledFieldRoundTripsAtZeroOneAndItsMaximum(Scaled field) throws Exception {
        for (int value : new int[] {0, 1, field.max() - 1, field.max()}) {
            StoredPanel original = withContent(c -> field.with().apply(value));

            String json = PanelCodec.write(original);

            assertThat(PanelCodec.read(json)).as("value %d", value).isEqualTo(original);
            if (value > 0 || field.zeroValid()) {
                assertThat(PanelValidator.validate(original.panel())).as("value %d", value).isEmpty();
            }
        }
    }

    @ParameterizedTest
    @MethodSource("scaledFields")
    void aScaledFieldAboveItsMaximumStillReadsAndIsLeftToTheValidator(Scaled field) throws Exception {
        StoredPanel original = withContent(c -> field.with().apply(field.max() + 1));

        StoredPanel read = PanelCodec.read(PanelCodec.write(original));

        assertThat(read).isEqualTo(original);
        assertThat(PanelValidator.validate(read.panel())).extracting(Violation::code).hasSize(field.name().startsWith("bend") ? 2 : 1)
                .allMatch(code -> code.startsWith("value.out_of_range"));
    }

    @Test
    void theMaximaAreWrittenAsPlainIntegers() throws Exception {
        StoredPanel original = withContent(c -> spacing(cable(c, 999_999, 99_999, 99_999), 999_999));

        String json = PanelCodec.write(original);

        assertThat(json).contains("\"voltageTenths\" : 999999", "\"frequencyHundredths\" : 99999",
                "\"crossSectionHundredths\" : 99999", "\"spacingTenths\" : 999999")
                .doesNotContainPattern(": -?\\d+[.eE]");
    }

    @Test
    void theIntExtremesRoundTripWithoutSaturation() throws Exception {
        StoredPanel original = withContent(c -> bend(cable(c, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE),
                Integer.MIN_VALUE, Integer.MAX_VALUE));

        assertThat(PanelCodec.read(PanelCodec.write(original))).isEqualTo(original);
    }

    // ---- phases ----

    @ParameterizedTest
    @ValueSource(strings = {"0", "2", "4", "-1", "1.0", "3.0", "\"3\"", "true", "null"})
    void anAtsPhasesValueOtherThanOneOrThreeIsRejected(String raw) throws Exception {
        PanelFormatException e = failure(withRaw("/content/rails/0/elements/2/phases", raw));

        assertThat(e.kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(e).hasMessageContaining("$.content.rails[0].elements[2].phases");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "2", "4", "-1", "1.0", "\"3\"", "true"})
    void anAccessoryPhasesValueOtherThanOneThreeOrNullIsRejected(String raw) throws Exception {
        assertThat(failure(withRaw("/content/rails/0/elements/3/phases", raw)).kind()).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(failure(withRaw("/content/rails/0/elements/4/phases", raw)).kind()).isEqualTo(Kind.INVALID_STRUCTURE);
    }

    @Test
    void anAtsMustCarryPhasesAndEachValueRoundTrips() throws Exception {
        assertThat(failure(modified(root -> ((ObjectNode) root.at("/content/rails/0/elements/2")).remove("phases")))
                .getMessage()).contains("elements[2].phases: missing");
        for (Phases phases : Phases.values()) {
            Ats ats = new Ats(id(11), 2, 4, "", "", false, AtsState.OFF, phases);
            StoredPanel original = withContent(c -> Panels.withRails(c, new Rail(id(1), 1500, List.of(ats), List.of(),
                    List.of())));

            assertThat(PanelCodec.read(PanelCodec.write(original))).isEqualTo(original);
        }
    }

    @Test
    void aSocketWithPhasesReadsAsAPanelTheValidatorReports() throws Exception {
        StoredPanel read = PanelCodec.read(withRaw("/content/rails/0/elements/4/phases", "3"));

        assertThat(((Accessory) read.panel().content().rails().get(0).elements().get(3)).phases())
                .isEqualTo(AccessoryPhases.THREE);
        assertThat(PanelValidator.validate(read.panel())).extracting(Violation::code)
                .contains("accessory.phases_forbidden");
    }

    @Test
    void anSpdWithNullPhasesReadsAsAPanelTheValidatorReports() throws Exception {
        StoredPanel read = PanelCodec.read(withRaw("/content/rails/0/elements/3/phases", "null"));

        assertThat(PanelValidator.validate(read.panel())).extracting(Violation::code)
                .contains("accessory.phases_required");
    }

    // ---- unpaired surrogates ----

    static Stream<String> stringPointers() {
        return Stream.of("/id", "/content/inputCables/0/id", "/content/inputCables/0/label",
                "/content/inputCables/0/wires/0/id", "/content/outputCables/0/description",
                "/content/outputCables/0/label", "/content/terminalRow/0/label", "/content/rails/0/id",
                "/content/rails/0/elements/0/label", "/content/rails/0/elements/0/marking",
                "/content/rails/0/busbars/0/firstElementId", "/content/wires/0/id",
                "/content/wires/0/start/cableWireId", "/content/wires/0/start/kind", "/content/wires/0/colour",
                "/content/inputCableSide");
    }

    @ParameterizedTest
    @MethodSource("stringPointers")
    void anUnpairedSurrogateIsRejectedInEveryStringExceptTheName(String pointer) throws Exception {
        for (String escaped : new String[] {"\\ud800", "\\udc00", "x\\ud83d", "\\udc00\\ud800"}) {
            PanelFormatException e = failure(withRaw(pointer, "\"" + escaped + "\""));

            assertThat(e.kind()).as(escaped).isEqualTo(Kind.INVALID_STRUCTURE);
            assertThat(e.getMessage()).contains(pathOf(pointer));
        }
    }

    @Test
    void anUnpairedSurrogateInTheNameIsReadAndReportedByTheValidator() throws Exception {
        StoredPanel read = PanelCodec.read(withRaw("/name", "\"a\\ud800b\""));

        assertThat(read.name()).isEqualTo("a\ud800b");
        assertThat(PanelValidator.validate(read.panel())).containsExactly(
                new Violation("name", "name.invalid_encoding", java.util.Map.of()));
    }

    @Test
    void aValidSurrogatePairIsAcceptedEverywhereIncludingTheName() throws Exception {
        StoredPanel read = PanelCodec.read(withRaw("/name", "\"\\ud83d\\ude00\""));

        assertThat(read.name()).isEqualTo("😀");
        assertThat(PanelCodec.read(withRaw("/content/inputCables/0/label", "\"\\ud83d\\ude00\"")).panel().content()
                .inputCables().get(0).label()).isEqualTo("😀");
    }

    static Stream<Arguments> panelsWithAnUnpairedSurrogate() {
        String bad = "x\ud800";
        Panel base = panel().panel();
        return Stream.of(
                Arguments.of(Named.of("name", stored(new Panel(base.id(), bad, base.content())))),
                Arguments.of(Named.of("panel id", stored(new Panel(bad, "ok", base.content())))),
                Arguments.of(Named.of("input cable label", withContent(c -> Panels.withCables(c,
                        List.of(new InputCable(id(900), bad, 2300, 5000, 400, c.inputCables().get(0).wires())),
                        c.outputCables())))),
                Arguments.of(Named.of("output cable description", withContent(c -> Panels.withCables(c,
                        c.inputCables(), List.of(new OutputCable(id(910), "", bad, OutputLoad.SOCKET,
                                c.outputCables().get(0).wires())))))),
                Arguments.of(Named.of("terminal block label", withContent(c -> Panels.withRows(c,
                        List.of(new TerminalBlock(id(701), 0, 1, 2, ItemColour.DEFAULT, bad)), List.of())))),
                Arguments.of(Named.of("element marking", withContent(c -> Panels.withRails(c, new Rail(id(1), 1500,
                        List.of(new Device(id(10), 0, 2, "", bad, false, DeviceStyle.BREAKER, true,
                                List.of(new Pole(false)))), List.of(), List.of()))))),
                Arguments.of(Named.of("last wire id", withContent(c -> {
                    Wire w = c.wires().get(1);
                    return Panels.withWires(c, List.of(c.wires().get(0), new Wire(bad, w.colour(), w.crossSection(),
                            w.start(), w.end(), w.bends())));
                }))));
    }

    @ParameterizedTest
    @MethodSource("panelsWithAnUnpairedSurrogate")
    void writingFailsAndWritesNothingToTheStream(StoredPanel bad) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        assertThatThrownBy(() -> PanelCodec.write(bad, out)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PanelCodec.write(bad)).isInstanceOf(IllegalArgumentException.class);

        assertThat(out.size()).isZero();
    }

    @Test
    void aValidSurrogatePairIsWrittenAsOneFourByteUtf8Character() throws Exception {
        Panel base = panel().panel();
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        PanelCodec.write(stored(new Panel(base.id(), "a😀b", base.content())), out);

        byte[] expected = "a😀b".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(expected).hasSize(6);
        assertThat(indexOf(out.toByteArray(), expected)).isNotNegative();
        assertThat(new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8)).doesNotContain("\\ud83d");
    }

    private static int indexOf(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= haystack.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    // ---- versions ----

    @ParameterizedTest
    @ValueSource(strings = {"2", "3", "99", "2147483647", "2147483648", "9223372036854775807",
            "99999999999999999999999999999999999999"})
    void anyGreaterIntegerVersionIsReportedAsNewer(String version) throws Exception {
        PanelFormatException e = failure(withRaw("/formatVersion", version));

        assertThat(e.kind()).isEqualTo(Kind.NEWER_VERSION);
        assertThat(e).hasMessageContaining("newer version").hasMessageContaining(version);
    }

    @Test
    void aNewerVersionWinsOverEveryOtherProblemInTheDocument() throws Exception {
        assertThat(failure("{\"formatVersion\": 2, \"somethingNew\": [1, 2]}").kind()).isEqualTo(Kind.NEWER_VERSION);
        assertThat(failure("{\"formatVersion\": 99999999999999999999}").kind()).isEqualTo(Kind.NEWER_VERSION);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "-2147483649", "-99999999999999999999", "1.0", "1e0", "2.5", "\"1\"", "true",
            "null", "[]", "{}"})
    void anOlderOrInvalidVersionIsUnsupportedNotNewer(String version) throws Exception {
        PanelFormatException e = failure(withRaw("/formatVersion", version));

        assertThat(e.kind()).isEqualTo(Kind.UNSUPPORTED_VERSION);
    }

    @Test
    void aVersionThatWrapsToOneAsAnIntIsNotAccepted() throws Exception {
        // 2^32 + 1 truncates to 1 as an int: it must be newer, never read as version 1
        assertThat(failure(withRaw("/formatVersion", "4294967297")).kind()).isEqualTo(Kind.NEWER_VERSION);
    }

    @Test
    void theCurrentVersionIsReadAndWritten() throws Exception {
        assertThat(tree(panel()).get("formatVersion").intValue()).isEqualTo(PanelCodec.FORMAT_VERSION);
        assertThat(PanelCodec.read(PanelCodec.write(panel()))).isEqualTo(panel());
    }

}
