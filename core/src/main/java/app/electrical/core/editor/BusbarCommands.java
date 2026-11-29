package app.electrical.core.editor;

import static app.electrical.core.editor.Edit.define;
import static app.electrical.core.editor.Edit.reject;

import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.Device;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.Limits;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import java.util.Optional;
import java.util.OptionalInt;

/** Commands on busbars. */
public final class BusbarCommands {

    private BusbarCommands() {
    }

    private record BusbarAt(int railIndex, Rail rail, int index, Busbar busbar) {
    }

    private static BusbarAt busbarAt(PanelContent content, String id) {
        for (int r = 0; r < content.rails().size(); r++) {
            Rail rail = content.rails().get(r);
            for (int i = 0; i < rail.busbars().size(); i++) {
                if (rail.busbars().get(i).id().equals(id)) {
                    return new BusbarAt(r, rail, i, rail.busbars().get(i));
                }
            }
        }
        throw reject(Rejection.NOT_FOUND, id);
    }

    /**
     * Adds a busbar anchored at a device; it covers as many adjacent free devices to the right as possible (at least
     * two, anchor included), otherwise {@link Rejection#BUSBAR_NO_ROOM}.
     */
    public static Command addBusbar(String id, BusbarType type, String firstElementId) {
        return define(content -> {
            Edit.ElementAt at = Edit.elementAt(content, firstElementId);
            if (!(at.element() instanceof Device)) {
                throw reject(Rejection.BUSBAR_NO_ROOM, "ats");
            }
            Rail rail = at.rail();
            if (rail.busbars().size() >= Limits.MAX_BUSBARS_PER_RAIL) {
                throw reject(Rejection.LIMIT, "busbars");
            }
            Edit.requireFreeId(content, id);
            int count = Busbars.maxCount(rail, firstElementId);
            if (count < Limits.MIN_BUSBAR_COUNT) {
                throw reject(Rejection.BUSBAR_NO_ROOM);
            }
            Busbar busbar = new Busbar(id, type, ItemColour.DEFAULT, firstElementId, count);
            Rail next = Edit.sortedRail(Edit.withBusbars(rail, Edit.append(rail.busbars(), busbar)));
            return Edit.settle(content, Edit.replaceRail(content, at.railIndex(), next), 0);
        });
    }

    /** A partial edit of a busbar: only the present fields change. */
    public record BusbarPatch(Optional<BusbarType> type, OptionalInt count, Optional<ItemColour> colour) {

        public static BusbarPatch none() {
            return new BusbarPatch(Optional.empty(), OptionalInt.empty(), Optional.empty());
        }

        public BusbarPatch withType(BusbarType value) {
            return new BusbarPatch(Optional.of(value), count, colour);
        }

        public BusbarPatch withCount(int value) {
            return new BusbarPatch(type, OptionalInt.of(value), colour);
        }

        public BusbarPatch withColour(ItemColour value) {
            return new BusbarPatch(type, count, Optional.of(value));
        }
    }

    /**
     * Changes the type, the colour and/or the covered count of a busbar. A type change deletes the wires on the feed
     * roles the new type lacks (the covered poles of a three-phase busbar may be re-phased); the count must stay
     * within 2..the adjacent free devices from the anchor.
     */
    public static Command updateBusbar(String id, BusbarPatch patch) {
        return define(content -> {
            BusbarAt at = busbarAt(content, id);
            Busbar busbar = at.busbar();
            BusbarType type = patch.type().orElse(busbar.type());
            int count = patch.count().orElse(busbar.count());
            ItemColour colour = patch.colour().orElse(busbar.colour());
            if (type == busbar.type() && count == busbar.count() && colour == busbar.colour()) {
                return Edit.Done.of(content);
            }
            if (count < Limits.MIN_BUSBAR_COUNT) {
                throw reject(Rejection.BUSBAR_RANGE);
            }
            if (count != busbar.count() && count > Busbars.maxCount(at.rail(), busbar.firstElementId(), id)) {
                throw reject(Rejection.BUSBAR_RANGE);
            }
            Busbar next = new Busbar(id, type, colour, busbar.firstElementId(), count);
            PanelContent after = Edit.replaceRail(content, at.railIndex(),
                    Edit.withBusbars(at.rail(), Edit.replaceAt(at.rail().busbars(), at.index(), next)));
            // wires on feed roles the new type does not have go with them (L3N -> L3 drops N, L3 -> LN drops L2/L3)
            boolean typeChanged = type != busbar.type();
            Edit.Done cascade = typeChanged
                    ? Edit.dropWires(after, e -> e instanceof Endpoint.BusbarFeed f && f.busbarId().equals(id)
                            && !type.feeds().contains(f.feedIndex()))
                    : Edit.Done.of(after);
            Edit.Done settled = Edit.settle(content, cascade.content(), cascade.removedWires());
            boolean rephased = typeChanged && (busbar.type().rotates() || type.rotates());
            return new Edit.Done(settled.content(), settled.removedWires(), rephased);
        });
    }

    /** Deletes a busbar with the wires on its feeds. */
    public static Command removeBusbar(String id) {
        return define(content -> {
            BusbarAt at = busbarAt(content, id);
            PanelContent after = Edit.replaceRail(content, at.railIndex(),
                    Edit.withBusbars(at.rail(), Edit.removeAt(at.rail().busbars(), at.index())));
            Edit.Done cascade = Edit.dropWires(after, e -> e instanceof Endpoint.BusbarFeed f
                    && f.busbarId().equals(id));
            return Edit.settle(content, cascade.content(), cascade.removedWires());
        });
    }
}
