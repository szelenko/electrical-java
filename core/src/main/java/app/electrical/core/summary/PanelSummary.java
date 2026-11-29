package app.electrical.core.summary;

import app.electrical.core.model.Busbar;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.shortcircuit.ShortCircuit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;

/** The content table of a panel as a tree of localised text (the web {@code panelSummary.ts}) for the on-screen summary. */
public final class PanelSummary {

    /** An item with nested lists (a cable's wires, a rail's devices, busbars and blocks). */
    public record Item(String text, List<Group> groups) {
        public Item {
            groups = List.copyOf(groups);
        }
    }

    /** A nested list; {@code empty} is shown instead of an empty list. */
    public record Group(Optional<String> heading, List<Item> items, Optional<String> empty) {
        public Group {
            items = List.copyOf(items);
        }
    }

    /** A section; {@code alert} is a highlighted line above the list (found short circuits). */
    public record Section(String id, String heading, List<String> notes, List<Item> items, Optional<String> empty,
                          Optional<String> alert) {
        public Section {
            notes = List.copyOf(notes);
            items = List.copyOf(items);
        }
    }

    private PanelSummary() {
    }

    private static Item leaf(String text) {
        return new Item(text, List.of());
    }

    public static List<Section> build(PanelContent content, List<ShortCircuit> shortCircuits, Translate t) {
        Describer d = new Describer(content, t);
        String none = t.get("common.none");
        List<Section> sections = new ArrayList<>();

        sections.add(new Section("input", t.get("panels.summary.inputCables"),
                List.of(placement(t, content.inputCableSide().code())),
                indexed(content.inputCables(), (i, cable) -> new Item(
                        cableTitle(t, i + 1, cable.label()) + ": " + d.rating(cable),
                        List.of(cableWires(t, d, cable.wires())))),
                Optional.empty(), Optional.empty()));
        sections.add(new Section("output", t.get("panels.summary.outputCables"),
                List.of(placement(t, content.outputCableSide().code())),
                indexed(content.outputCables(), (i, cable) -> new Item(
                        cableTitle(t, i + 1, cable.label()) + ": " + cable.description(),
                        List.of(cableWires(t, d, cable.wires())))),
                Optional.of(none), Optional.empty()));
        for (Row row : Row.values()) {
            sections.add(new Section("row-" + row.code(), t.get("domain.rowTitle." + row.code()), List.of(),
                    content.row(row).stream().map(block -> leaf(t.get("panels.summary.rowBlock",
                            "name", block.label().isEmpty() ? t.get("panels.summary.defaultBlock") : block.label(),
                            "width", block.widthModules(), "count", block.terminalCount(),
                            "colour", d.colourOrGrey(block.colour())))).toList(),
                    Optional.of(none), Optional.empty()));
        }
        sections.add(new Section("rails", t.get("panels.summary.rails"),
                List.of(t.get("panels.summary.railWidth", "n", content.railWidthModules())),
                indexed(content.rails(), (i, rail) -> railItem(t, d, i, rail)),
                Optional.of(none), Optional.empty()));
        sections.add(new Section("wires", t.get("panels.summary.wires"),
                List.of(t.get("panels.summary.wireCount", "n", content.wires().size())),
                indexed(content.wires(), (i, wire) -> leaf(d.describeWire(i))), Optional.empty(), Optional.empty()));
        List<Item> groups = indexed(shortCircuits, (i, group) -> {
            Describer.GroupView view = d.describeShortCircuit(group);
            return leaf(t.get("panels.summary.group", "n", i + 1, "sources", String.join("; ", view.sources()),
                    "wires", view.wires().isEmpty() ? t.get("panels.summary.noWires")
                            : String.join(", ", view.wires())));
        });
        sections.add(new Section("sc", t.get("panels.summary.shortCircuits"), List.of(), groups,
                Optional.of(t.get("panels.summary.noShortCircuits")),
                shortCircuits.isEmpty() ? Optional.empty()
                        : Optional.of(t.get("panels.summary.foundShortCircuits", "n", shortCircuits.size()))));
        return sections;
    }

    private static Item railItem(Translate t, Describer d, int i, Rail rail) {
        String none = t.get("common.none");
        List<Group> groups = new ArrayList<>();
        groups.add(new Group(Optional.of(t.get("panels.summary.devices")),
                rail.elements().stream().map(e -> leaf(d.describeElement(e))).toList(), Optional.of(none)));
        if (!rail.busbars().isEmpty()) {
            groups.add(new Group(Optional.of(t.get("panels.summary.busbars")),
                    rail.busbars().stream().map(b -> leaf(busbar(t, d, b))).toList(), Optional.empty()));
        }
        groups.add(new Group(Optional.of(t.get("panels.summary.terminalBlocks")),
                rail.terminalBlocks().stream().map(b -> leaf(railBlock(t, d, b))).toList(), Optional.of(none)));
        return new Item(t.get("panels.summary.rail", "n", i + 1,
                "spacing", Describer.decimal(rail.spacingTenths(), 1)),
                groups);
    }

    private static String busbar(Translate t, Describer d, Busbar busbar) {
        return t.get("panels.summary.busbar", "type", Describer.busbarTypeName(busbar.type()), "n", busbar.count(),
                "colour", d.colourOrGrey(busbar.colour()));
    }

    private static String railBlock(Translate t, Describer d, TerminalBlock block) {
        if (block.label().isEmpty()) {
            return t.get("panels.summary.railBlock", "width", block.widthModules(), "count", block.terminalCount(),
                    "colour", d.colourOrGrey(block.colour()));
        }
        return t.get("panels.summary.railBlockLabelled", "label", block.label(), "width", block.widthModules(),
                "count", block.terminalCount(), "colour", d.colourOrGrey(block.colour()));
    }

    private static Group cableWires(Translate t, Describer d, List<CableWire> wires) {
        return new Group(Optional.empty(), indexed(wires, (j, wire) -> leaf(t.get("panels.summary.wire",
                "n", j + 1, "colour", d.colourName(wire.colour())))), Optional.empty());
    }

    private static String cableTitle(Translate t, int n, String label) {
        return label.isEmpty() ? t.get("panels.summary.cable", "n", n)
                : t.get("panels.summary.cableLabelled", "n", n, "label", label);
    }

    private static String placement(Translate t, String sideCode) {
        return t.get("panels.summary.placement", "side", t.get("domain.cableSide." + sideCode));
    }

    private static <T> List<Item> indexed(List<T> list, BiFunction<Integer, T, Item> f) {
        List<Item> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            out.add(f.apply(i, list.get(i)));
        }
        return out;
    }
}
