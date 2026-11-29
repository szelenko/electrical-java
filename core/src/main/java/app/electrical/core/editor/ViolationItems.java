package app.electrical.core.editor;

import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Maps the path of a violation ({@code content.rails[1].elements[0].label}) to the item it belongs to. */
public final class ViolationItems {

    private static final Pattern SEGMENT = Pattern.compile("([A-Za-z]+)(?:\\[(\\d+)])?");

    private record Segment(String name, int index) {
    }

    private ViolationItems() {
    }

    /** The item of the path, or empty when the path is general or the item does not exist. */
    public static Optional<ItemRef> resolve(PanelContent content, String path) {
        List<Segment> segments = new ArrayList<>();
        Matcher m = SEGMENT.matcher(path);
        while (m.find()) {
            segments.add(new Segment(m.group(1), m.group(2) == null ? -1 : Integer.parseInt(m.group(2))));
        }
        if (segments.size() < 2 || !segments.get(0).name().equals("content") || segments.get(1).index() < 0) {
            return Optional.empty();
        }
        Segment s1 = segments.get(1);
        Segment s2 = segments.size() > 2 ? segments.get(2) : null;
        int i = s1.index();
        switch (s1.name()) {
            case "terminalRow", "bottomTerminalRow" -> {
                var row = s1.name().equals("terminalRow") ? content.terminalRow() : content.bottomTerminalRow();
                return i < row.size() ? Optional.of(new ItemRef(ItemRef.Kind.BLOCK, row.get(i).id()))
                        : Optional.empty();
            }
            case "rails" -> {
                return i < content.rails().size() ? Optional.of(railItem(content.rails().get(i), s2))
                        : Optional.empty();
            }
            case "inputCables" -> {
                if (i >= content.inputCables().size()) {
                    return Optional.empty();
                }
                var cable = content.inputCables().get(i);
                if (s2 != null && s2.name().equals("wires") && s2.index() >= 0 && s2.index() < cable.wires().size()) {
                    return Optional.of(new ItemRef(ItemRef.Kind.CABLE_WIRE, cable.wires().get(s2.index()).id()));
                }
                return Optional.of(new ItemRef(ItemRef.Kind.INPUT_CABLE, cable.id()));
            }
            case "outputCables" -> {
                if (i >= content.outputCables().size()) {
                    return Optional.empty();
                }
                var cable = content.outputCables().get(i);
                if (s2 != null && s2.name().equals("wires") && s2.index() >= 0 && s2.index() < cable.wires().size()) {
                    return Optional.of(new ItemRef(ItemRef.Kind.CABLE_WIRE, cable.wires().get(s2.index()).id()));
                }
                return Optional.of(new ItemRef(ItemRef.Kind.OUTPUT_CABLE, cable.id()));
            }
            case "wires" -> {
                return i < content.wires().size()
                        ? Optional.of(new ItemRef(ItemRef.Kind.WIRE, content.wires().get(i).id())) : Optional.empty();
            }
            default -> {
                return Optional.empty();
            }
        }
    }

    private static ItemRef railItem(Rail rail, Segment s2) {
        ItemRef found = new ItemRef(ItemRef.Kind.RAIL, rail.id());
        if (s2 == null || s2.index() < 0) {
            return found;
        }
        int k = s2.index();
        return switch (s2.name()) {
            case "busbars" -> k < rail.busbars().size()
                    ? new ItemRef(ItemRef.Kind.BUSBAR, rail.busbars().get(k).id()) : found;
            case "elements" -> k < rail.elements().size()
                    ? new ItemRef(ItemRef.Kind.ELEMENT, rail.elements().get(k).id()) : found;
            case "terminalBlocks" -> k < rail.terminalBlocks().size()
                    ? new ItemRef(ItemRef.Kind.BLOCK, rail.terminalBlocks().get(k).id()) : found;
            default -> found;
        };
    }
}
