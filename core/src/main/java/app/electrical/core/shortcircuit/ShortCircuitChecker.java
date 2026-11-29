package app.electrical.core.shortcircuit;

import app.electrical.core.model.Accessory;
import app.electrical.core.model.Ats;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarCoverage;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.Device;
import app.electrical.core.model.Element;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Rail;
import app.electrical.core.model.RailItem;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure short-circuit check (panel-domain, "Short-circuit check"): union-find over electrical nodes.
 * Every wire of every input cable is a separate source potential; a short circuit is any connected group
 * holding two or more sources. Tolerant of invalid content (nothing throws).
 */
public final class ShortCircuitChecker {

    private ShortCircuitChecker() {
    }

    /** The short-circuit groups, sorted by their first source id. */
    public static List<ShortCircuit> check(PanelContent content) {
        Nodes nodes = new Nodes();

        Map<String, String> sourceNodes = new LinkedHashMap<>();
        for (InputCable cable : content.inputCables()) {
            for (CableWire wire : cable.wires()) {
                String node = Endpoint.cableWireKey(wire.id());
                sourceNodes.put(node, wire.id());
                nodes.find(node);
            }
        }
        for (Wire wire : content.wires()) {
            nodes.union(wire.start().nodeKey(), wire.end().nodeKey());
        }
        content.terminalRow().forEach(block -> joinBar(nodes, block));
        content.bottomTerminalRow().forEach(block -> joinBar(nodes, block));
        for (Rail rail : content.rails()) {
            for (Element element : rail.elements()) {
                switch (element) {
                    case Device device -> joinDevice(nodes, device);
                    case Ats ats -> joinAts(nodes, ats);
                    // accessory and coil terminals are nodes without unions: only wires attached to them join anything
                    case Accessory _ -> { }
                }
            }
            rail.terminalBlocks().forEach(block -> joinBar(nodes, block));
            joinBusbars(nodes, rail);
        }

        Map<String, List<String>> sourcesByRoot = new LinkedHashMap<>();
        sourceNodes.forEach((node, wireId) ->
                sourcesByRoot.computeIfAbsent(nodes.find(node), root -> new ArrayList<>()).add(wireId));
        sourcesByRoot.values().removeIf(sources -> sources.size() < 2);
        if (sourcesByRoot.isEmpty()) {
            return List.of();
        }

        Map<String, List<String>> wiresByRoot = new HashMap<>();
        for (Wire wire : content.wires()) {
            String root = nodes.find(wire.start().nodeKey());
            if (sourcesByRoot.containsKey(root)) {
                wiresByRoot.computeIfAbsent(root, r -> new ArrayList<>()).add(wire.id());
            }
        }

        List<ShortCircuit> groups = new ArrayList<>();
        sourcesByRoot.forEach((root, sources) -> {
            List<String> sortedSources = new ArrayList<>(sources);
            sortedSources.sort(Comparator.naturalOrder());
            List<String> wireIds = new ArrayList<>(wiresByRoot.getOrDefault(root, List.of()));
            wireIds.sort(Comparator.naturalOrder());
            groups.add(new ShortCircuit(sortedSources, wireIds));
        });
        groups.sort(Comparator.comparing(group -> group.sources().get(0)));
        return groups;
    }

    private static void joinBar(Nodes nodes, TerminalBlock block) {
        for (int i = 1; i < block.terminalCount(); i++) {
            nodes.union(Endpoint.blockKey(block.id(), 0), Endpoint.blockKey(block.id(), i));
        }
    }

    private static void joinDevice(Nodes nodes, Device device) {
        for (int i = 0; i < device.poles().size(); i++) {
            if (device.on() || device.poles().get(i).transit()) {
                nodes.union(pole(device.id(), i, PoleSide.INPUT), pole(device.id(), i, PoleSide.OUTPUT));
            }
        }
    }

    /** Output {@code i} joins input {@code A[i]} (state A) or {@code B[i]} (state B), cut to the output count. */
    private static void joinAts(Nodes nodes, Ats ats) {
        if (ats.state() == AtsState.OFF) {
            return;
        }
        List<Integer> inputs = ats.state() == AtsState.A ? Ats.SOURCE_A : Ats.SOURCE_B;
        int outputs = Ats.outputCount(ats.phases());
        for (int output = 0; output < outputs; output++) {
            nodes.union(pole(ats.id(), inputs.get(output), PoleSide.INPUT), pole(ats.id(), output, PoleSide.OUTPUT));
        }
    }

    private static void joinBusbars(Nodes nodes, Rail rail) {
        if (rail.busbars().isEmpty()) {
            return;
        }
        List<RailItem> items = BusbarCoverage.railItems(rail);
        for (Busbar busbar : rail.busbars()) {
            List<Device> devices = BusbarCoverage.walk(items, busbar).devices();
            if (busbar.type().rotates()) {
                joinRotating(nodes, busbar, devices);
                continue;
            }
            for (Device device : devices) {
                nodes.union(feed(busbar, 0), pole(device.id(), 0, PoleSide.INPUT));
                if (busbar.type() == BusbarType.LN && device.poles().size() >= 2) {
                    nodes.union(feed(busbar, 1), pole(device.id(), 1, PoleSide.INPUT));
                }
            }
        }
    }

    /**
     * L3 / L3N: a phase counter runs over the covered devices; per device the poles take the next phases and
     * the last pole of a 2- or 4-pole device is N (feed 1 on L3N, unjoined on L3).
     */
    private static void joinRotating(Nodes nodes, Busbar busbar, List<Device> devices) {
        int k = 0;
        for (Device device : devices) {
            int poles = device.poles().size();
            int phasePoles = poles >= 3 ? 3 : 1;
            // min(): tolerance for invalid content only; a pole-less device has no phase pole to join
            // (it still advances the counter by one, like a 1-pole device)
            for (int pole = 0; pole < Math.min(phasePoles, poles); pole++) {
                int feed = BusbarType.PHASE_FEEDS.get((k + pole) % 3);
                nodes.union(feed(busbar, feed), pole(device.id(), pole, PoleSide.INPUT));
            }
            k += phasePoles;
            if ((poles == 2 || poles == 4) && busbar.type().hasNeutral()) {
                nodes.union(feed(busbar, BusbarType.NEUTRAL_FEED), pole(device.id(), poles - 1, PoleSide.INPUT));
            }
        }
    }

    private static String pole(String elementId, int index, PoleSide side) {
        return Endpoint.poleKey(elementId, index, side);
    }

    private static String feed(Busbar busbar, int feedIndex) {
        return Endpoint.feedKey(busbar.id(), feedIndex);
    }

    /** Union-find over node keys. */
    private static final class Nodes {
        private final Map<String, String> parent = new HashMap<>();

        String find(String node) {
            parent.putIfAbsent(node, node);
            String root = node;
            while (!parent.get(root).equals(root)) {
                root = parent.get(root);
            }
            String current = node;
            while (!current.equals(root)) {
                String next = parent.get(current);
                parent.put(current, root);
                current = next;
            }
            return root;
        }

        void union(String a, String b) {
            String rootA = find(a);
            String rootB = find(b);
            if (!rootA.equals(rootB)) {
                parent.put(rootB, rootA);
            }
        }
    }
}
