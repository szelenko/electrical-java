package app.electrical.core.shortcircuit;

import app.electrical.core.model.PanelContent;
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
        Connectivity nodes = Connectivity.of(content);
        Map<String, String> sourceNodes = nodes.sourceNodes();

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
}
