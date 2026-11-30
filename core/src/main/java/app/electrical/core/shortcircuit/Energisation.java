package app.electrical.core.shortcircuit;

import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Wire;
import java.util.HashSet;
import java.util.Set;

/**
 * Which panel wires carry voltage (panel-domain, "Themes"): a wire is energised when its node shares a connected
 * component with at least one input-cable wire, in the same connectivity as the short-circuit check. Switched-off
 * devices and an ATS in state off cut it; a short circuit does not change it.
 */
public final class Energisation {

    private Energisation() {
    }

    /** The ids of the energised panel wires. */
    public static Set<String> energisedWires(PanelContent content) {
        Connectivity connectivity = Connectivity.of(content);
        Set<String> sourceRoots = new HashSet<>();
        for (String node : connectivity.sourceNodes().keySet()) {
            sourceRoots.add(connectivity.find(node));
        }
        Set<String> energised = new HashSet<>();
        for (Wire wire : content.wires()) {
            if (sourceRoots.contains(connectivity.find(wire.start().nodeKey()))) {
                energised.add(wire.id());
            }
        }
        return Set.copyOf(energised);
    }
}
