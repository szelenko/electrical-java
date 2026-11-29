package app.electrical.core.support;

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
import app.electrical.core.model.Coded;
import app.electrical.core.model.ContactSide;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.Device;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Element;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.Limits;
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
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Test-only adapter: converts the online {@code content} JSON (the shape of the shared fixtures' {@code panel})
 * into the Java {@link PanelContent}. {@code layoutVersion} is ignored (only the current layout exists in the
 * Java model). Decimals become fixed-scale integers: bends and rail spacing in tenths of a millimetre, voltage in
 * tenths, frequency and cross-section in hundredths; a null colour is {@link ItemColour#DEFAULT}, a null accessory
 * {@code phases} is {@link AccessoryPhases#NONE}, a missing or null ATS {@code phases} is 1.
 *
 * <p>Content the Java model cannot represent (fields of another element kind, an endpoint with the fields of
 * another kind, an unknown enum value, a missing required field, a decimal with more places than its scale, a
 * phases value other than 1 or 3) throws {@link UnrepresentableException}; the
 * callers skip such cases explicitly.
 */
public final class OnlineContentAdapter {

    private OnlineContentAdapter() {
    }

    public static PanelContent toContent(JsonNode n) throws UnrepresentableException {
        return new PanelContent(
                integer(n, "railWidthModules"),
                code(CableSide.class, text(n, "inputCableSide")),
                code(CableSide.class, text(n, "outputCableSide")),
                list(n, "inputCables", OnlineContentAdapter::inputCable),
                list(n, "outputCables", OnlineContentAdapter::outputCable),
                list(n, "terminalRow", OnlineContentAdapter::block),
                list(n, "bottomTerminalRow", OnlineContentAdapter::block),
                list(n, "rails", OnlineContentAdapter::rail),
                list(n, "wires", OnlineContentAdapter::wire));
    }

    // ---- helpers ----

    @FunctionalInterface
    private interface Mapper<T> {
        T apply(JsonNode node) throws UnrepresentableException;
    }

    private static <T> List<T> list(JsonNode n, String field, Mapper<T> mapper) throws UnrepresentableException {
        JsonNode array = required(n, field);
        if (!array.isArray()) {
            throw new UnrepresentableException(field + " is not a list");
        }
        List<T> result = new ArrayList<>();
        for (JsonNode item : array) {
            result.add(mapper.apply(item));
        }
        return result;
    }

    private static JsonNode required(JsonNode n, String field) throws UnrepresentableException {
        JsonNode value = n.get(field);
        if (value == null || value.isNull()) {
            throw new UnrepresentableException("required field '" + field + "' is missing or null");
        }
        return value;
    }

    private static boolean absent(JsonNode n, String field) {
        JsonNode value = n.get(field);
        return value == null || value.isNull();
    }

    private static void forbid(JsonNode n, String where, String... fields) throws UnrepresentableException {
        for (String field : fields) {
            if (!absent(n, field)) {
                throw new UnrepresentableException(where + " must not carry '" + field + "'");
            }
        }
    }

    private static String text(JsonNode n, String field) throws UnrepresentableException {
        JsonNode value = required(n, field);
        if (!value.isTextual()) {
            throw new UnrepresentableException(field + " is not a string");
        }
        return value.textValue();
    }

    private static int integer(JsonNode n, String field) throws UnrepresentableException {
        JsonNode value = required(n, field);
        if (!value.isIntegralNumber() || !value.canConvertToInt()) {
            throw new UnrepresentableException(field + " is not an integer");
        }
        return value.intValue();
    }

    private static boolean bool(JsonNode n, String field) throws UnrepresentableException {
        JsonNode value = required(n, field);
        if (!value.isBoolean()) {
            throw new UnrepresentableException(field + " is not a boolean");
        }
        return value.booleanValue();
    }

    private static double number(JsonNode n, String field) throws UnrepresentableException {
        JsonNode value = required(n, field);
        if (!value.isNumber()) {
            throw new UnrepresentableException(field + " is not a number");
        }
        return value.doubleValue();
    }

    private static <E extends Enum<E> & Coded> E code(Class<E> type, String text) throws UnrepresentableException {
        for (E constant : type.getEnumConstants()) {
            if (constant.code().equals(text)) {
                return constant;
            }
        }
        throw new UnrepresentableException("unknown " + type.getSimpleName() + " value '" + text + "'");
    }

    private static ItemColour itemColour(JsonNode n) throws UnrepresentableException {
        if (absent(n, "colour")) {
            return ItemColour.DEFAULT;
        }
        return ItemColour.of(code(WireColour.class, text(n, "colour")));
    }

    // ---- model ----

    private static CableWire cableWire(JsonNode n) throws UnrepresentableException {
        return new CableWire(text(n, "id"), code(WireColour.class, text(n, "colour")));
    }

    private static InputCable inputCable(JsonNode n) throws UnrepresentableException {
        return new InputCable(text(n, "id"), text(n, "label"), scaled(n, "voltage", Limits.SCALE_VOLTAGE),
                scaled(n, "frequency", Limits.SCALE_FREQUENCY),
                scaled(n, "crossSection", Limits.SCALE_CABLE_CROSS_SECTION), list(n, "wires", OnlineContentAdapter::cableWire));
    }

    private static OutputCable outputCable(JsonNode n) throws UnrepresentableException {
        return new OutputCable(text(n, "id"), text(n, "label"), text(n, "description"),
                code(OutputLoad.class, text(n, "load")), list(n, "wires", OnlineContentAdapter::cableWire));
    }

    private static TerminalBlock block(JsonNode n) throws UnrepresentableException {
        return new TerminalBlock(text(n, "id"), integer(n, "offsetModules"), integer(n, "widthModules"),
                integer(n, "terminalCount"), itemColour(n), text(n, "label"));
    }

    private static Rail rail(JsonNode n) throws UnrepresentableException {
        return new Rail(text(n, "id"), scaled(n, "spacingMm", Limits.SCALE_SPACING),
                list(n, "elements", OnlineContentAdapter::element),
                list(n, "terminalBlocks", OnlineContentAdapter::block),
                list(n, "busbars", OnlineContentAdapter::busbar));
    }

    private static Busbar busbar(JsonNode n) throws UnrepresentableException {
        return new Busbar(text(n, "id"), code(BusbarType.class, text(n, "type")), itemColour(n),
                text(n, "firstElementId"), integer(n, "count"));
    }

    private static Element element(JsonNode n) throws UnrepresentableException {
        String kind = text(n, "kind");
        String id = text(n, "id");
        int offset = integer(n, "offsetModules");
        int width = integer(n, "widthModules");
        String label = text(n, "label");
        String marking = text(n, "marking");
        boolean swapped = bool(n, "sidesSwapped");
        return switch (kind) {
            case "device" -> {
                forbid(n, "a device", "state", "accessoryType", "phases");
                List<Pole> poles = list(n, "poles", p -> new Pole(bool(p, "transit")));
                yield new Device(id, offset, width, label, marking, swapped,
                        code(DeviceStyle.class, text(n, "style")), bool(n, "on"), poles);
            }
            case "ats" -> {
                forbid(n, "an ATS", "on", "poles", "style", "accessoryType");
                Phases phases = absent(n, "phases") ? Phases.ONE : phases(integer(n, "phases"));
                yield new Ats(id, offset, width, label, marking, swapped, code(AtsState.class, text(n, "state")),
                        phases);
            }
            case "accessory" -> {
                forbid(n, "an accessory", "on", "poles", "style", "state");
                yield new Accessory(id, offset, width, label, marking, swapped,
                        code(AccessoryType.class, text(n, "accessoryType")),
                        absent(n, "phases") ? AccessoryPhases.NONE
                                : phases(integer(n, "phases")) == Phases.THREE ? AccessoryPhases.THREE
                                        : AccessoryPhases.ONE);
            }
            default -> throw new UnrepresentableException("unknown element kind '" + kind + "'");
        };
    }

    private static Wire wire(JsonNode n) throws UnrepresentableException {
        return new Wire(text(n, "id"), code(WireColour.class, text(n, "colour")),
                code(CrossSection.class, text(n, "crossSection")), endpoint(required(n, "start")),
                endpoint(required(n, "end")), list(n, "bends", OnlineContentAdapter::bend));
    }

    private static Bend bend(JsonNode n) throws UnrepresentableException {
        return new Bend(tenths(n, "x"), tenths(n, "y"));
    }

    private static Phases phases(int count) throws UnrepresentableException {
        return Phases.of(count).orElseThrow(() -> new UnrepresentableException("phases " + count + " is not 1 or 3"));
    }

    /** Millimetres with one decimal to integer tenths. */
    private static int tenths(JsonNode n, String field) throws UnrepresentableException {
        return scaled(n, field, 1);
    }

    /** A decimal to an integer in units of 10^-scale; more places than the scale (or a huge value) is unrepresentable. */
    private static int scaled(JsonNode n, String field, int scale) throws UnrepresentableException {
        number(n, field);
        BigDecimal value = n.get(field).decimalValue();
        BigDecimal units = value.movePointRight(scale);
        if (units.stripTrailingZeros().scale() > 0) {
            throw new UnrepresentableException(field + " " + value + " has more than " + scale + " decimals");
        }
        try {
            return units.setScale(0, RoundingMode.UNNECESSARY).intValueExact();
        } catch (ArithmeticException e) {
            throw new UnrepresentableException(field + " " + value + " does not fit the stored integer");
        }
    }

    private static Endpoint endpoint(JsonNode n) throws UnrepresentableException {
        String kind = text(n, "kind");
        return switch (kind) {
            case "pole" -> {
                forbid(n, "a pole endpoint", "terminalBlockId", "terminalIndex", "cableWireId", "busbarId",
                        "feedIndex", "contactSide");
                yield new Endpoint.PoleTerminal(text(n, "elementId"), integer(n, "poleIndex"),
                        code(PoleSide.class, text(n, "side")));
            }
            case "terminal" -> {
                forbid(n, "a terminal endpoint", "elementId", "poleIndex", "side", "cableWireId", "busbarId",
                        "feedIndex");
                yield new Endpoint.BlockTerminal(text(n, "terminalBlockId"), integer(n, "terminalIndex"),
                        code(ContactSide.class, text(n, "contactSide")));
            }
            case "cableWire" -> {
                forbid(n, "a cableWire endpoint", "elementId", "poleIndex", "side", "terminalBlockId",
                        "terminalIndex", "busbarId", "feedIndex", "contactSide");
                yield new Endpoint.CableWireRef(text(n, "cableWireId"));
            }
            case "busbar" -> {
                forbid(n, "a busbar endpoint", "elementId", "poleIndex", "side", "terminalBlockId",
                        "terminalIndex", "cableWireId", "contactSide");
                yield new Endpoint.BusbarFeed(text(n, "busbarId"), integer(n, "feedIndex"));
            }
            default -> throw new UnrepresentableException("unknown endpoint kind '" + kind + "'");
        };
    }
}
