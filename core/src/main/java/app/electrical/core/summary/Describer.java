package app.electrical.core.summary;

import app.electrical.core.model.Accessory;
import app.electrical.core.model.AccessoryPhases;
import app.electrical.core.model.Ats;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.Device;
import app.electrical.core.model.Element;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Phases;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import app.electrical.core.shortcircuit.ShortCircuit;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Localised descriptions of the panel's items (the web {@code panelContent.ts}): elements, wire endpoints, panel wires
 * and short-circuit groups. Texts come through {@link Translate}; the core never looks up a language.
 */
public final class Describer {

    private static final List<String> ATS_INPUT_LINES = List.of("L", "N", "L", "N", "L2", "L3", "L2", "L3");
    private static final List<String> ATS_OUTPUT_LINES = List.of("L", "N", "L2", "L3");
    private static final List<String> ROLE_NAMES = List.of("L", "L2", "L3", "N", "PE");

    private final PanelContent content;
    private final Translate t;

    public Describer(PanelContent content, Translate t) {
        this.content = content;
        this.t = t;
    }

    /** The sources and the wires of a short-circuit group as readable names. */
    public record GroupView(List<String> sources, List<String> wires) {
    }

    public GroupView describeShortCircuit(ShortCircuit group) {
        return new GroupView(group.sources().stream().map(this::inputWireLabel).toList(),
                group.wireIds().stream().map(this::panelWireLabel).toList());
    }

    /** "230 V, 50 Hz, 4 mm²" of an input cable (the numbers are formatted by the language of {@link Translate}). */
    public String rating(InputCable cable) {
        return t.get("domain.units.rating", "v", decimal(cable.voltageTenths(), 1),
                "f", decimal(cable.frequencyHundredths(), 2), "s", decimal(cable.crossSectionHundredths(), 2));
    }

    public String describeWire(int index) {
        return describePanelWire(content.wires().get(index), index);
    }

    public String describeEndpointOf(Endpoint endpoint) {
        return describeEndpoint(endpoint);
    }

    public String colourOrGrey(ItemColour colour) {
        return colour.wireColour().map(this::colourName).orElseGet(() -> t.get("domain.colour.default"));
    }

    // ---- descriptions (the web's panelContent.ts) ----

    public String colourName(WireColour colour) {
        return t.get("domain.colour." + colour.code());
    }

    private String elementTitle(String typeName, Element element) {
        return Stream.of(typeName, element.label(), element.marking().isEmpty() ? "" : "(" + element.marking() + ")")
                .filter(part -> !part.isEmpty()).collect(Collectors.joining(" "));
    }

    public String describeElement(Element element) {
        return switch (element) {
            case Ats ats -> {
                String summary = t.get("domain.element.atsSummary", "title", elementTitle(t.get("domain.ats.name"), ats),
                        "width", ats.widthModules(), "state", t.get("domain.ats.state." + ats.state().code()));
                yield ats.phases() == Phases.THREE
                        ? summary + ", " + t.get("domain.element.phases", "n", ats.phases().count()) : summary;
            }
            case Accessory accessory -> {
                List<String> parts = new ArrayList<>();
                parts.add(elementTitle(t.get("domain.accessory.type." + accessory.type().code()), accessory));
                parts.add(t.get("domain.element.modules", "n", accessory.widthModules()));
                if (accessory.phases() != AccessoryPhases.NONE) {
                    parts.add(t.get("domain.element.phases", "n", accessory.phases() == AccessoryPhases.THREE ? 3 : 1));
                }
                yield String.join(", ", parts);
            }
            case Device device -> {
                List<String> parts = new ArrayList<>();
                parts.add(elementTitle(t.get("domain.deviceStyle." + device.style().code()), device));
                parts.add(t.get("domain.element.modules", "n", device.widthModules()));
                parts.add(t.get("domain.element.poles", "n", device.poles().size()));
                parts.add(t.get(device.on() ? "domain.element.on" : "domain.element.off"));
                String transit = IntStream.range(0, device.poles().size()).filter(i -> device.poles().get(i).transit())
                        .mapToObj(i -> String.valueOf(i + 1)).collect(Collectors.joining(", "));
                if (!transit.isEmpty()) {
                    parts.add(t.get("domain.element.transit", "list", transit));
                }
                yield String.join(", ", parts);
            }
        };
    }

    private String inputWireLabel(String wireId) {
        for (int i = 0; i < content.inputCables().size(); i++) {
            List<CableWire> wires = content.inputCables().get(i).wires();
            for (int j = 0; j < wires.size(); j++) {
                if (wires.get(j).id().equals(wireId)) {
                    return t.get("domain.cableWire.input", "cable", i + 1, "wire", j + 1,
                            "colour", colourName(wires.get(j).colour()));
                }
            }
        }
        return wireId;
    }

    private String cableWireDescription(String wireId) {
        String input = inputWireLabel(wireId);
        if (!input.equals(wireId)) {
            return input;
        }
        for (int i = 0; i < content.outputCables().size(); i++) {
            List<CableWire> wires = content.outputCables().get(i).wires();
            for (int j = 0; j < wires.size(); j++) {
                if (wires.get(j).id().equals(wireId)) {
                    return t.get("domain.cableWire.output", "cable", i + 1, "wire", j + 1,
                            "colour", colourName(wires.get(j).colour()));
                }
            }
        }
        return wireId;
    }

    private String panelWireLabel(String wireId) {
        for (int i = 0; i < content.wires().size(); i++) {
            if (content.wires().get(i).id().equals(wireId)) {
                return t.get("domain.panelWire.short", "n", i + 1);
            }
        }
        return wireId;
    }

    private String describePanelWire(Wire wire, int index) {
        return t.get("domain.panelWire.full", "n", index + 1, "colour", colourName(wire.colour()),
                "crossSection", new BigDecimal(wire.crossSection().code()), "from", describeEndpoint(wire.start()),
                "to", describeEndpoint(wire.end()));
    }

    private String describeEndpoint(Endpoint endpoint) {
        return switch (endpoint) {
            case Endpoint.CableWireRef ref -> cableWireDescription(ref.cableWireId());
            case Endpoint.PoleTerminal pole -> describePole(pole);
            case Endpoint.BusbarFeed feed -> describeFeed(feed);
            case Endpoint.BlockTerminal block -> describeBlockTerminal(block);
        };
    }

    private String describeFeed(Endpoint.BusbarFeed feed) {
        List<Busbar> all = content.rails().stream().flatMap(r -> r.busbars().stream()).toList();
        int index = indexOf(all, b -> b.id().equals(feed.busbarId()));
        if (index < 0) {
            return t.get("domain.endpoint.busbar", "type", "?", "n", "?", "feed", lineName(feed.feedIndex(), false));
        }
        Busbar busbar = all.get(index);
        return t.get("domain.endpoint.busbar", "type", busbarTypeName(busbar.type()), "n", index + 1,
                "feed", feedRoleName(busbar.type(), feed.feedIndex()));
    }

    private String describePole(Endpoint.PoleTerminal pole) {
        List<Element> all = content.rails().stream().flatMap(r -> r.elements().stream()).toList();
        int index = indexOf(all, e -> e.id().equals(pole.elementId()));
        if (index < 0) {
            return t.get("domain.endpoint.device", "name", "?", "pole", pole.poleIndex() + 1,
                    "side", t.get("domain.side." + pole.side().code()));
        }
        Element element = all.get(index);
        String name = !element.marking().isEmpty() ? element.marking()
                : !element.label().isEmpty() ? element.label() : t.get("domain.ordinal", "n", index + 1);
        if (element instanceof Ats ats) {
            boolean threePhase = ats.phases() == Phases.THREE;
            if (pole.side() == PoleSide.INPUT) {
                boolean sourceA = Ats.SOURCE_A.contains(pole.poleIndex());
                return t.get("domain.endpoint.atsInput", "name", name,
                        "source", t.get(sourceA ? "domain.ats.sourceA" : "domain.ats.sourceB"),
                        "line", atsLine(ATS_INPUT_LINES, pole.poleIndex(), threePhase));
            }
            return t.get("domain.endpoint.atsOutput", "name", name,
                    "line", atsLine(ATS_OUTPUT_LINES, pole.poleIndex(), threePhase));
        }
        if (element instanceof Accessory accessory) {
            return t.get("domain.endpoint.accessory", "kind", t.get("domain.accessory.type." + accessory.type().code()),
                    "name", name, "role", accessoryRoleName(pole.poleIndex(), accessory.phases()));
        }
        if (pole.side() == PoleSide.COIL) {
            return t.get("domain.endpoint.coil", "name", name, "terminal", pole.poleIndex() == 0 ? "A1" : "A2");
        }
        return t.get("domain.endpoint.device", "name", name, "pole", pole.poleIndex() + 1,
                "side", t.get("domain.side." + pole.side().code()));
    }

    private String describeBlockTerminal(Endpoint.BlockTerminal terminal) {
        String side = t.get("domain.contactSide." + terminal.contactSide().code());
        for (Row row : Row.values()) {
            List<TerminalBlock> blocks = content.row(row);
            int rowIndex = indexOf(blocks, b -> b.id().equals(terminal.terminalBlockId()));
            if (rowIndex >= 0) {
                TerminalBlock block = blocks.get(rowIndex);
                return t.get("domain.endpoint.rowBlock", "row", t.get("domain.rowIn." + row.code()),
                        "name", block.label().isEmpty() ? t.get("domain.ordinal", "n", rowIndex + 1) : block.label(),
                        "terminal", terminal.terminalIndex() + 1, "side", side);
            }
        }
        List<TerminalBlock> all = content.rails().stream().flatMap(r -> r.terminalBlocks().stream()).toList();
        int index = indexOf(all, b -> b.id().equals(terminal.terminalBlockId()));
        String name = index >= 0 && !all.get(index).label().isEmpty() ? all.get(index).label()
                : t.get("domain.ordinal", "n", index < 0 ? "?" : (Object) (index + 1));
        return t.get("domain.endpoint.railBlock", "name", name, "terminal", terminal.terminalIndex() + 1, "side", side);
    }

    private static <T> int indexOf(List<T> list, Predicate<T> match) {
        for (int i = 0; i < list.size(); i++) {
            if (match.test(list.get(i))) {
                return i;
            }
        }
        return -1;
    }

    private static String atsLine(List<String> lines, int index, boolean threePhase) {
        String line = index >= 0 && index < lines.size() ? lines.get(index) : "?";
        return threePhase && line.equals("L") ? "L1" : line;
    }

    private static String accessoryRoleName(int role, AccessoryPhases phases) {
        if (role == 0) {
            return phases == AccessoryPhases.THREE ? "L1" : "L";
        }
        return role > 0 && role < ROLE_NAMES.size() ? ROLE_NAMES.get(role) : "?";
    }

    public static String busbarTypeName(BusbarType type) {
        return switch (type) {
            case L -> "L";
            case LN -> "L+N";
            case L3 -> "3P";
            case L3N -> "3P+N";
        };
    }

    /** A fixed-scale integer as a number without trailing zeros ({@code 2300, 1} gives {@code 230}). */
    public static BigDecimal decimal(int scaled, int scale) {
        return BigDecimal.valueOf(scaled, scale).stripTrailingZeros();
    }

    // ---- names shared with the UI (contact titles, tooltips) ----

    /** Source letter ({@code A} / {@code B}) and line name of ATS input role {@code index}. */
    public static String[] atsInputName(int index, Phases phases) {
        return new String[] {Ats.SOURCE_A.contains(index) ? "A" : "B",
                atsLine(ATS_INPUT_LINES, index, phases == Phases.THREE)};
    }

    /** Line name of ATS output role {@code index}. */
    public static String atsOutputName(int index, Phases phases) {
        return atsLine(ATS_OUTPUT_LINES, index, phases == Phases.THREE);
    }

    /** Name of an accessory terminal role: {@code L} ({@code L1} on three phases), {@code L2}, {@code L3}, {@code N}, {@code PE}. */
    public static String accessoryRole(int role, AccessoryPhases phases) {
        return accessoryRoleName(role, phases);
    }

    /** Name of a feed role of a busbar type. */
    public static String feedRoleName(BusbarType type, int role) {
        return lineName(role, type.rotates());
    }

    private static String lineName(int role, boolean rotates) {
        return switch (role) {
            case 0 -> rotates ? "L1" : "L";
            case 1 -> "N";
            case 2 -> "L2";
            case 3 -> "L3";
            default -> "?";
        };
    }
}
