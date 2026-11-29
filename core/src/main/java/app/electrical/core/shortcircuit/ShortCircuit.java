package app.electrical.core.shortcircuit;

import java.util.List;

/**
 * A group of conductively joined terminals that holds two or more different source potentials.
 *
 * @param sources ids of the input-cable wires in the group, sorted
 * @param wireIds ids of the panel wires in the group, sorted
 */
public record ShortCircuit(List<String> sources, List<String> wireIds) {

    public ShortCircuit {
        sources = List.copyOf(sources);
        wireIds = List.copyOf(wireIds);
    }
}
