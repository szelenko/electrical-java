package app.electrical.core.validation;

import app.electrical.core.model.Accessory;
import app.electrical.core.model.AccessoryPhases;
import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.Ats;
import app.electrical.core.model.Bend;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarCoverage;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.ContactSide;
import app.electrical.core.model.Device;
import app.electrical.core.model.Element;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.Limits;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Rail;
import app.electrical.core.model.RailItem;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Text;
import app.electrical.core.model.Wire;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validation of a panel against the domain rules (mirror of the backend {@code PanelContentValidator}; the
 * backend is the source of truth). Returns violations and never throws for invalid data. Paths mirror the
 * online payload paths ({@code content.rails[2].elements[0].widthModules}); the panel id is reported on
 * {@code id}, the panel name on {@code name}. At most {@value #MAX_VIOLATIONS} violations are returned.
 *
 * <p>Rules that the immutable model makes unrepresentable (an ATS with poles, a device without a style,
 * a wire endpoint with the fields of another kind, an unknown colour, a phases value other than 1 or 3, a
 * decimal with too many places, ...) have no violation; the file codec rejects such data when reading.
 * Decimal values are fixed-scale integers, so only their range is checked here.
 *
 * <p>The name is checked as given, after Unicode NFC normalisation (all name rules and the length, counted in
 * code points, run on that one form). Callers normalise the user's input through {@link PanelNames#normalize}
 * first (trim + NFC) and store the result; a name that still has surrounding whitespace is reported.
 */
public final class PanelValidator {

    public static final int MAX_VIOLATIONS = 200;

    /** The one id pattern: a lowercase RFC 4122 UUID (also used by the storage for file names). */
    public static final Pattern UUID_PATTERN =
            Pattern.compile("^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$");
    private static final Pattern SURROUNDING_SEPARATOR = Pattern.compile("^[\\p{Z}\\t\\n\\r\\x00\\x0B]|[\\p{Z}\\t\\n\\r\\x00\\x0B]$");
    private static final Pattern CONTROL = Pattern.compile("\\p{Cc}");
    private static final List<Integer> ANY_ROLE = List.of(0, 1, 2, 3, 4);

    private PanelValidator() {
    }

    /** Violations of the name ({@code name}) followed by those of the content ({@code content...}). */
    public static List<Violation> validate(Panel panel) {
        Run run = new Run();
        run.claimId(panel.id(), "id");
        checkName(run, panel.name());
        new ContentCheck(run, panel.content()).run();
        return List.copyOf(run.list);
    }

    /** Violations of a panel name as typed (normalise it with {@link PanelNames#normalize} first). */
    public static List<Violation> validateName(String name) {
        Run run = new Run();
        checkName(run, name);
        return List.copyOf(run.list);
    }

    /** Violations of the content only. */
    public static List<Violation> validateContent(PanelContent content) {
        Run run = new Run();
        new ContentCheck(run, content).run();
        return List.copyOf(run.list);
    }

    private static void checkName(Run run, String raw) {
        if (Text.hasUnpairedSurrogate(raw)) {
            run.add("name", "name.invalid_encoding");
            return;
        }
        String name = Normalizer.normalize(raw, Normalizer.Form.NFC);
        if (PanelNames.normalize(name).isEmpty()) {
            run.add("name", "name.blank");
            return;
        }
        if (SURROUNDING_SEPARATOR.matcher(name).find()) {
            run.add("name", "name.surrounding_whitespace");
            return;
        }
        if (CONTROL.matcher(name).find()) {
            run.add("name", "name.control_characters");
            return;
        }
        if (name.codePointCount(0, name.length()) > Limits.MAX_PANEL_NAME_LENGTH) {
            run.add("name", "name.too_long", Map.of("max", Limits.MAX_PANEL_NAME_LENGTH));
        }
    }

    private static final class Run {
        final List<Violation> list = new ArrayList<>();
        private final Set<String> claimed = new HashSet<>();

        void add(String path, String code) {
            add(path, code, Map.of());
        }

        void add(String path, String code, Map<String, Object> params) {
            if (list.size() < MAX_VIOLATIONS) {
                list.add(new Violation(path, code, params));
            }
        }

        void claimId(String id, String path) {
            if (!UUID_PATTERN.matcher(id).matches()) {
                add(path, "id.invalid");
            } else if (!claimed.add(id)) {
                add(path, "id.duplicate");
            }
        }

        boolean intRange(int value, int min, int max, String path) {
            if (value < min || value > max) {
                add(path, "value.out_of_range", Map.of("min", min, "max", max));
                return false;
            }
            return true;
        }

        void maxLength(String value, int max, String path) {
            if (value.codePointCount(0, value.length()) > max) {
                add(path, "value.too_long", Map.of("max", max));
            }
        }

        /**
         * A fixed-scale decimal (value in units of 10^-scale) in {@code (0, max]} when {@code positive}, otherwise
         * in {@code [0, max]}. The violation parameters are the decimal bounds.
         */
        void scaledRange(int value, int max, int scale, boolean positive, String path) {
            if (value < 0 || value > max || (positive && value == 0)) {
                add(path, positive ? "value.out_of_range_above_min" : "value.out_of_range",
                        Map.of("min", 0.0, "max", max / Math.pow(10, scale)));
            }
        }
    }

    /** Terminals an element offers to wires; an accessory has explicit role sets per side. */
    private record Terminals(int inputs, int outputs, boolean coil, boolean accessory,
                             List<Integer> accessoryInput, List<Integer> accessoryOutput) {
        static Terminals counts(int inputs, int outputs, boolean coil) {
            return new Terminals(inputs, outputs, coil, false, List.of(), List.of());
        }

        static Terminals accessory(List<Integer> input, List<Integer> output) {
            return new Terminals(0, 0, false, true, input, output);
        }
    }

    private record Span(int offset, int end, String path) {
    }

    private record BlockInfo(int count, boolean inRow) {
    }

    private static final class ContentCheck {
        private final Run run;
        private final PanelContent content;
        private final Set<String> cableWires = new HashSet<>();
        private final Map<String, Terminals> terminals = new HashMap<>();
        private final Map<String, BlockInfo> blocks = new HashMap<>();
        private final Map<String, List<Integer>> busbars = new HashMap<>();
        private int railWidth = -1;

        ContentCheck(Run run, PanelContent content) {
            this.run = run;
            this.content = content;
        }

        void run() {
            boolean railWidthOk = run.intRange(content.railWidthModules(), Limits.MIN_RAIL_WIDTH,
                    Limits.MAX_RAIL_WIDTH, "content.railWidthModules");
            railWidth = railWidthOk ? content.railWidthModules() : -1;
            cables();
            terminalRow(Row.TOP, "terminalRow");
            terminalRow(Row.BOTTOM, "bottomTerminalRow");
            rails();
            wires();
        }

        // ---- cables ----

        private void cables() {
            int inputs = content.inputCables().size();
            if (inputs < 1) {
                run.add("content.inputCables", "input_cables.required");
            } else if (inputs > Limits.MAX_INPUT_CABLES) {
                run.add("content.inputCables", "input_cables.too_many", Map.of("max", Limits.MAX_INPUT_CABLES));
            }
            for (int i = 0; i < inputs; i++) {
                InputCable cable = content.inputCables().get(i);
                String path = "content.inputCables[" + i + "]";
                run.claimId(cable.id(), path + ".id");
                run.maxLength(cable.label(), Limits.MAX_CABLE_LABEL_LENGTH, path + ".label");
                run.scaledRange(cable.voltageTenths(), Limits.MAX_VOLTAGE_TENTHS, Limits.SCALE_VOLTAGE, true,
                        path + ".voltage");
                run.scaledRange(cable.frequencyHundredths(), Limits.MAX_FREQUENCY_HUNDREDTHS,
                        Limits.SCALE_FREQUENCY, false, path + ".frequency");
                run.scaledRange(cable.crossSectionHundredths(), Limits.MAX_CABLE_CROSS_SECTION_HUNDREDTHS,
                        Limits.SCALE_CABLE_CROSS_SECTION, true, path + ".crossSection");
                cableWires(cable.wires(), path);
            }
            if (content.outputCables().size() > Limits.MAX_OUTPUT_CABLES) {
                run.add("content.outputCables", "output_cables.too_many", Map.of("max", Limits.MAX_OUTPUT_CABLES));
            }
            for (int i = 0; i < content.outputCables().size(); i++) {
                OutputCable cable = content.outputCables().get(i);
                String path = "content.outputCables[" + i + "]";
                run.claimId(cable.id(), path + ".id");
                run.maxLength(cable.label(), Limits.MAX_CABLE_LABEL_LENGTH, path + ".label");
                run.maxLength(cable.description(), Limits.MAX_DESCRIPTION_LENGTH, path + ".description");
                cableWires(cable.wires(), path);
            }
        }

        private void cableWires(List<CableWire> wires, String path) {
            if (wires.size() < Limits.MIN_CABLE_WIRES || wires.size() > Limits.MAX_CABLE_WIRES) {
                run.add(path + ".wires", "cable.wire_count",
                        Map.of("min", Limits.MIN_CABLE_WIRES, "max", Limits.MAX_CABLE_WIRES));
            }
            for (int j = 0; j < wires.size(); j++) {
                run.claimId(wires.get(j).id(), path + ".wires[" + j + "].id");
                cableWires.add(wires.get(j).id());
            }
        }

        // ---- terminal rows ----

        private void terminalRow(Row row, String property) {
            List<TerminalBlock> list = content.row(row);
            if (list.size() > Limits.MAX_ROW_BLOCKS) {
                run.add("content." + property, "row.too_many_blocks",
                        Map.of("max", Limits.MAX_ROW_BLOCKS, "row", row.code()));
            }
            List<Span> spans = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                TerminalBlock block = list.get(i);
                String path = "content." + property + "[" + i + "]";
                run.claimId(block.id(), path + ".id");
                run.maxLength(block.label(), Limits.MAX_LABEL_LENGTH, path + ".label");
                boolean countOk = run.intRange(block.terminalCount(), 1, Limits.MAX_ROW_BLOCK_TERMINALS,
                        path + ".terminalCount");
                int expected = Limits.rowBlockWidth(block.terminalCount());
                if (countOk && block.widthModules() >= 1 && block.widthModules() != expected) {
                    run.add(path + ".widthModules", "row.block_width_mismatch", Map.of("expected", expected));
                }
                blocks.put(block.id(), new BlockInfo(block.terminalCount(), true));
                collectSpan(spans, railWidth, block.offsetModules(), block.widthModules(), path,
                        "row.does_not_fit", Map.of("row", row.code()));
            }
            checkOverlaps(spans, "row.overlap", Map.of("row", row.code()));
        }

        // ---- rails ----

        private void rails() {
            if (content.rails().size() > Limits.MAX_RAILS) {
                run.add("content.rails", "rails.too_many", Map.of("max", Limits.MAX_RAILS));
            }
            for (int i = 0; i < content.rails().size(); i++) {
                Rail rail = content.rails().get(i);
                String path = "content.rails[" + i + "]";
                run.claimId(rail.id(), path + ".id");
                run.scaledRange(rail.spacingTenths(), Limits.MAX_SPACING_TENTHS, Limits.SCALE_SPACING, false,
                        path + ".spacingMm");

                List<Span> spans = new ArrayList<>();
                boolean geometryOk = railWidth >= 0;
                for (int j = 0; j < rail.elements().size(); j++) {
                    Element element = rail.elements().get(j);
                    String itemPath = path + ".elements[" + j + "]";
                    run.claimId(element.id(), itemPath + ".id");
                    element(element, itemPath);
                    geometryOk = collectSpan(spans, railWidth, element.offsetModules(), element.widthModules(),
                            itemPath, "rail.does_not_fit", Map.of()) && geometryOk;
                }
                for (int j = 0; j < rail.terminalBlocks().size(); j++) {
                    TerminalBlock block = rail.terminalBlocks().get(j);
                    String itemPath = path + ".terminalBlocks[" + j + "]";
                    run.claimId(block.id(), itemPath + ".id");
                    run.maxLength(block.label(), Limits.MAX_LABEL_LENGTH, itemPath + ".label");
                    run.intRange(block.terminalCount(), 1, Limits.MAX_RAIL_BLOCK_TERMINALS,
                            itemPath + ".terminalCount");
                    if (block.widthModules() >= 1 && block.widthModules() != 1) {
                        run.add(itemPath + ".widthModules", "rail_block.width");
                    }
                    blocks.put(block.id(), new BlockInfo(block.terminalCount(), false));
                    geometryOk = collectSpan(spans, railWidth, block.offsetModules(), block.widthModules(),
                            itemPath, "rail.does_not_fit", Map.of()) && geometryOk;
                }
                geometryOk = checkOverlaps(spans, "rail.overlap", Map.of()) && geometryOk;
                busbars(rail, path, geometryOk);
            }
        }

        private void element(Element element, String path) {
            run.maxLength(element.label(), Limits.MAX_LABEL_LENGTH, path + ".label");
            run.maxLength(element.marking(), Limits.MAX_MARKING_LENGTH, path + ".marking");
            switch (element) {
                case Accessory accessory -> accessory(accessory, path);
                case Ats ats -> {
                    if (ats.widthModules() >= 1 && ats.widthModules() < Limits.ATS_MIN_WIDTH) {
                        run.add(path + ".widthModules", "ats.too_narrow", Map.of("min", Limits.ATS_MIN_WIDTH));
                    }
                    terminals.put(ats.id(), Terminals.counts(Ats.inputCount(ats.phases()),
                            Ats.outputCount(ats.phases()), false));
                }
                case Device device -> device(device, path);
            }
        }

        private void device(Device device, String path) {
            int poles = device.poles().size();
            int maxPoles = Limits.maxPolesForWidth(device.widthModules());
            if (device.hasCoil()) {
                int maxCoil = Limits.maxCoilPolesForWidth(device.widthModules());
                if (poles < 1 || poles > maxCoil) {
                    run.add(path + ".poles", "device.pole_count_coil", Map.of("max", maxCoil));
                }
            } else if (poles < 1 || poles > maxPoles) {
                run.add(path + ".poles", "device.pole_count",
                        Map.of("max", maxPoles, "perModule", Limits.MAX_POLES_PER_MODULE));
            }
            terminals.put(device.id(), Terminals.counts(poles, poles, device.hasCoil()));
        }

        private void accessory(Accessory accessory, String path) {
            AccessoryType type = accessory.type();
            AccessoryPhases phases = accessory.phases();
            boolean phasesOk = true;
            if (type.hasPhases()) {
                if (phases == AccessoryPhases.NONE) {
                    run.add(path + ".phases", "accessory.phases_required");
                    phasesOk = false;
                }
            } else if (phases != AccessoryPhases.NONE) {
                run.add(path + ".phases", "accessory.phases_forbidden");
            }
            // a missing phases value is reported once on the element; any role is accepted on its wires
            AccessoryType.Terminals roles = phasesOk ? type.terminals(phases) : null;
            terminals.put(accessory.id(), roles == null
                    ? Terminals.accessory(ANY_ROLE, ANY_ROLE)
                    : Terminals.accessory(roles.input(), roles.output()));
        }

        /** Returns false when the span has an offset/width/fit violation. */
        private boolean collectSpan(List<Span> spans, int limit, int offset, int width, String path,
                                    String fitCode, Map<String, Object> fitParams) {
            boolean valid = true;
            if (offset < 0) {
                run.add(path + ".offsetModules", "value.negative");
                valid = false;
            }
            if (width < 1) {
                run.add(path + ".widthModules", "value.too_small", Map.of("min", 1));
                valid = false;
            }
            boolean fits = !(valid && limit >= 0 && (long) offset + width > limit);
            if (!fits) {
                run.add(path + ".offsetModules", fitCode, fitParams);
            }
            if (valid) {
                spans.add(new Span(offset, offset + width, path));
            }
            return valid && fits;
        }

        /** Returns false when some span overlaps another. */
        private boolean checkOverlaps(List<Span> spans, String code, Map<String, Object> params) {
            boolean clean = true;
            List<Span> sorted = new ArrayList<>(spans);
            sorted.sort(Comparator.comparingInt(Span::offset).thenComparingInt(Span::end));
            int previousEnd = 0;
            for (Span span : sorted) {
                if (span.offset() < previousEnd) {
                    run.add(span.path() + ".offsetModules", code, params);
                    clean = false;
                }
                previousEnd = Math.max(previousEnd, span.end());
            }
            return clean;
        }

        // ---- busbars ----

        private void busbars(Rail rail, String path, boolean geometryOk) {
            List<Busbar> list = rail.busbars();
            if (list.size() > Limits.MAX_BUSBARS_PER_RAIL) {
                run.add(path + ".busbars", "busbars.too_many", Map.of("max", Limits.MAX_BUSBARS_PER_RAIL));
                // over the cap the payload is rejected anyway: no per-busbar checks, no id registration
                return;
            }
            Map<String, Element> anchors = new HashMap<>();
            for (Element element : rail.elements()) {
                anchors.putIfAbsent(element.id(), element);
            }
            List<RailItem> items = geometryOk ? BusbarCoverage.railItems(rail) : List.of();
            Set<String> covered = new HashSet<>();
            for (int k = 0; k < list.size(); k++) {
                Busbar busbar = list.get(k);
                String busbarPath = path + ".busbars[" + k + "]";
                run.claimId(busbar.id(), busbarPath + ".id");
                busbars.put(busbar.id(), busbar.type().feeds());
                boolean countOk = run.intRange(busbar.count(), Limits.MIN_BUSBAR_COUNT, Limits.MAX_BUSBAR_COUNT,
                        busbarPath + ".count");

                Element anchor = anchors.get(busbar.firstElementId());
                if (anchor == null) {
                    run.add(busbarPath + ".firstElementId", "busbar.anchor_missing");
                    continue;
                }
                if (!(anchor instanceof Device device)) {
                    run.add(busbarPath + ".firstElementId", "busbar.anchor_not_device");
                    continue;
                }
                if (device.hasCoil()) {
                    run.add(busbarPath + ".firstElementId", "busbar.anchor_has_coil");
                    continue;
                }
                if (!countOk || !geometryOk) {
                    continue;
                }
                BusbarCoverage.Result coverage = BusbarCoverage.walk(items, busbar);
                switch (coverage.reason()) {
                    case NONE, ANCHOR_MISSING -> { }
                    case TOO_FEW -> run.add(busbarPath + ".count", "busbar.too_few", Map.of("count", busbar.count()));
                    case FOREIGN_ITEM -> run.add(busbarPath + ".count", "busbar.foreign_item");
                    case GAP -> run.add(busbarPath + ".count", "busbar.gap");
                    case COIL_DEVICE -> run.add(busbarPath + ".count", "busbar.coil_device");
                    case MIXED_SIDES -> run.add(busbarPath, "busbar.mixed_sides");
                }
                if (coverage.devices().stream().anyMatch(d -> covered.contains(d.id()))) {
                    run.add(busbarPath + ".firstElementId", "busbar.already_covered");
                }
                coverage.devices().forEach(d -> covered.add(d.id()));
            }
        }

        // ---- wires ----

        private void wires() {
            if (content.wires().size() > Limits.MAX_WIRES) {
                run.add("content.wires", "wires.too_many", Map.of("max", Limits.MAX_WIRES));
            }
            long totalBends = 0;
            for (int i = 0; i < content.wires().size(); i++) {
                Wire wire = content.wires().get(i);
                String path = "content.wires[" + i + "]";
                run.claimId(wire.id(), path + ".id");
                boolean startOk = endpoint(wire.start(), path + ".start");
                boolean endOk = endpoint(wire.end(), path + ".end");
                if (startOk && endOk && wire.start().nodeKey().equals(wire.end().nodeKey())) {
                    run.add(path + ".end", "wire.same_ends");
                }
                List<Bend> bends = wire.bends();
                if (bends.size() > Limits.MAX_BENDS_PER_WIRE) {
                    run.add(path + ".bends", "bends.too_many_per_wire", Map.of("max", Limits.MAX_BENDS_PER_WIRE));
                }
                for (int k = 0; k < bends.size(); k++) {
                    coordinate(bends.get(k).x(), path + ".bends[" + k + "].x");
                    coordinate(bends.get(k).y(), path + ".bends[" + k + "].y");
                }
                totalBends += bends.size();
            }
            if (totalBends > Limits.MAX_TOTAL_BENDS) {
                run.add("content.wires", "bends.too_many_total", Map.of("max", Limits.MAX_TOTAL_BENDS));
            }
        }

        private void coordinate(int tenths, String path) {
            if (tenths < 0 || tenths > Limits.MAX_COORD_U) {
                run.add(path, "value.out_of_range", Map.of("min", 0.0, "max", Limits.MAX_COORD_U / 10.0));
            }
        }

        private boolean endpoint(Endpoint endpoint, String path) {
            return switch (endpoint) {
                case Endpoint.PoleTerminal pole -> poleEndpoint(pole, path);
                case Endpoint.BlockTerminal terminal -> blockEndpoint(terminal, path);
                case Endpoint.BusbarFeed feed -> feedEndpoint(feed, path);
                case Endpoint.CableWireRef ref -> {
                    if (!cableWires.contains(ref.cableWireId())) {
                        run.add(path, "endpoint.cable_wire_unknown");
                        yield false;
                    }
                    yield true;
                }
            };
        }

        private boolean poleEndpoint(Endpoint.PoleTerminal pole, String path) {
            Terminals element = terminals.get(pole.elementId());
            if (element == null) {
                run.add(path, "endpoint.element_unknown");
                return false;
            }
            int index = pole.poleIndex();
            if (element.accessory()) {
                List<Integer> allowed = switch (pole.side()) {
                    case INPUT -> element.accessoryInput();
                    case OUTPUT -> element.accessoryOutput();
                    case COIL -> List.of();
                };
                if (!allowed.contains(index)) {
                    run.add(path, "endpoint.terminal_unknown");
                    return false;
                }
                return true;
            }
            if (pole.side() == PoleSide.COIL && !element.coil()) {
                run.add(path, "endpoint.terminal_unknown");
                return false;
            }
            int poles = switch (pole.side()) {
                case INPUT -> element.inputs();
                case COIL -> 2;
                case OUTPUT -> element.outputs();
            };
            if (index < 0 || index >= poles) {
                run.add(path + ".poleIndex", "value.out_of_range", Map.of("min", 0, "max", poles - 1));
                return false;
            }
            return true;
        }

        private boolean blockEndpoint(Endpoint.BlockTerminal terminal, String path) {
            BlockInfo block = blocks.get(terminal.terminalBlockId());
            if (block == null) {
                run.add(path, "endpoint.block_unknown");
                return false;
            }
            boolean ok = true;
            if (terminal.terminalIndex() < 0 || terminal.terminalIndex() >= block.count()) {
                run.add(path + ".terminalIndex", "value.out_of_range", Map.of("min", 0, "max", block.count() - 1));
                ok = false;
            }
            ContactSide side = terminal.contactSide();
            boolean sideOk = block.inRow()
                    ? side == ContactSide.TOP || side == ContactSide.BOTTOM
                    : side == ContactSide.LEFT || side == ContactSide.RIGHT;
            if (!sideOk) {
                run.add(path + ".contactSide", block.inRow() ? "endpoint.contact_side_row" : "endpoint.contact_side_rail");
                ok = false;
            }
            return ok;
        }

        private boolean feedEndpoint(Endpoint.BusbarFeed feed, String path) {
            List<Integer> feeds = busbars.get(feed.busbarId());
            if (feeds == null) {
                run.add(path, "endpoint.busbar_unknown");
                return false;
            }
            int maxFeed = feeds.stream().mapToInt(Integer::intValue).max().orElse(0);
            if (feed.feedIndex() < 0 || feed.feedIndex() > maxFeed) {
                run.add(path + ".feedIndex", "value.out_of_range", Map.of("min", 0, "max", maxFeed));
                return false;
            }
            if (!feeds.contains(feed.feedIndex())) {
                run.add(path + ".feedIndex", "endpoint.feed_unknown");
                return false;
            }
            return true;
        }
    }
}
