package app.electrical.core.editor;

import static app.electrical.core.editor.Edit.define;
import static app.electrical.core.editor.Edit.reject;

import app.electrical.core.model.Limits;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Commands on the rails of a panel and the panel-wide rail width. */
public final class RailCommands {

    private RailCommands() {
    }

    private static int requireSpacing(int spacingTenths) {
        if (spacingTenths < 0 || spacingTenths > Limits.MAX_SPACING_TENTHS) {
            throw reject(Rejection.INVALID, "spacing");
        }
        return spacingTenths;
    }

    /** Adds an empty rail with the given centre-to-centre spacing from the previous one. */
    public static Command addRail(String id, int spacingTenths) {
        return define(content -> {
            if (content.rails().size() >= Limits.MAX_RAILS) {
                throw reject(Rejection.LIMIT, "rails");
            }
            requireSpacing(spacingTenths);
            Edit.requireFreeId(content, id);
            Rail created = new Rail(id, spacingTenths, List.of(), List.of(), List.of());
            PanelContent after = Edit.withRails(content, Edit.append(content.rails(), created));
            Edit.requireDrawingInRange(after);
            return Edit.settle(content, after, 0);
        });
    }

    /** Adds a rail with the default spacing (150 mm). */
    public static Command addRail(String id) {
        return addRail(id, Limits.DEFAULT_RAIL_SPACING_TENTHS);
    }

    /** Deletes a rail with everything on it and the wires attached to it. */
    public static Command removeRail(String railId) {
        return define(content -> {
            int index = Edit.railIndexOf(content, railId);
            Rail rail = content.rails().get(index);
            Set<String> ids = new HashSet<>();
            rail.elements().forEach(e -> ids.add(e.id()));
            rail.terminalBlocks().forEach(b -> ids.add(b.id()));
            rail.busbars().forEach(b -> ids.add(b.id()));
            PanelContent without = Edit.withRails(content, Edit.removeAt(content.rails(), index));
            Edit.Done cascade = Edit.dropWires(without, Edit.onItems(ids));
            return Edit.settle(content, cascade.content(), cascade.removedWires());
        });
    }

    /** Sets the centre-to-centre distance of a rail from the previous one. */
    public static Command setRailSpacing(String railId, int spacingTenths) {
        return define(content -> {
            int index = Edit.railIndexOf(content, railId);
            Rail rail = content.rails().get(index);
            if (spacingTenths == rail.spacingTenths()) {
                return Edit.Done.of(content);
            }
            requireSpacing(spacingTenths);
            PanelContent after = Edit.replaceRail(content, index,
                    new Rail(rail.id(), spacingTenths, rail.elements(), rail.terminalBlocks(), rail.busbars()));
            Edit.requireDrawingInRange(after);
            return Edit.settle(content, after, 0);
        });
    }

    /**
     * Sets the width of every rail (1..60 modules); rejected when an item or a row block would no longer fit.
     */
    public static Command setRailWidth(int widthModules) {
        return define(content -> {
            if (widthModules == content.railWidthModules()) {
                return Edit.Done.of(content);
            }
            Placement.checkRailWidth(content, widthModules).ifPresent(error -> {
                throw reject(error);
            });
            PanelContent after = Edit.withRailWidth(content, widthModules);
            Edit.requireDrawingInRange(after);
            return Edit.settle(content, after, 0);
        });
    }
}
