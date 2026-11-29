package app.electrical.core.editor;

import static app.electrical.core.editor.Edit.define;
import static app.electrical.core.editor.Edit.reject;

import app.electrical.core.model.Accessory;
import app.electrical.core.model.AccessoryPhases;
import app.electrical.core.model.Ats;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarCoverage;
import app.electrical.core.model.Device;
import app.electrical.core.model.Element;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.Limits;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Pole;
import app.electrical.core.model.Phases;
import app.electrical.core.model.Rail;
import app.electrical.core.model.RailItem;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/** Commands on elements (devices, ATS, accessories) and the placement of rail items. */
public final class ElementCommands {

    /** Where a copy is dropped: a rail (elements, ATS, rail blocks) or a terminal row (row blocks). */
    public sealed interface CopyTarget {
        record OnRail(String railId) implements CopyTarget {
        }

        record InRow(Row row) implements CopyTarget {
        }
    }

    private ElementCommands() {
    }

    // ---- add ----

    /** A surge protector and a lamp have 1 or 3 phases, a socket none. */
    private static void checkAccessory(Accessory accessory) {
        boolean phased = accessory.type().hasPhases();
        if (phased ? accessory.phases() == AccessoryPhases.NONE : accessory.phases() != AccessoryPhases.NONE) {
            throw reject(Rejection.INVALID, "phases");
        }
    }

    public static Command addElement(String railId, Element element) {
        return define(content -> {
            int railIndex = Edit.railIndexOf(content, railId);
            Rail rail = content.rails().get(railIndex);
            Edit.requireFreeId(content, element.id());
            Edit.requireText(element.label(), Limits.MAX_LABEL_LENGTH);
            Edit.requireText(element.marking(), Limits.MAX_MARKING_LENGTH);
            switch (element) {
                case Ats ats -> {
                    if (ats.widthModules() < Limits.ATS_MIN_WIDTH) {
                        throw reject(Rejection.TOO_NARROW_FOR_ATS);
                    }
                }
                case Device device -> {
                    if (device.hasCoil()) {
                        if (!Placement.coilPolesFit(device.poles().size(), device.widthModules())) {
                            throw reject(Rejection.TOO_NARROW_FOR_COIL);
                        }
                    } else if (device.poles().isEmpty()
                            || device.poles().size() > Limits.maxPolesForWidth(device.widthModules())) {
                        throw reject(Rejection.TOO_NARROW_FOR_POLES);
                    }
                }
                case Accessory accessory -> checkAccessory(accessory);
            }
            Placement.checkPlacement(rail, content.railWidthModules(), element.offsetModules(),
                    element.widthModules()).ifPresent(error -> {
                        throw reject(error);
                    });
            Rail next = Edit.sortedRail(Edit.withElements(rail, Edit.append(rail.elements(), element)));
            return Edit.settle(content, Edit.replaceRail(content, railIndex, next), 0);
        });
    }

    // ---- update ----

    private static void rejectKind() {
        throw reject(Rejection.INVALID, "kind");
    }

    private static Ats patchAts(Ats ats, ElementPatch patch) {
        if (patch.poleCount().isPresent() || patch.on().isPresent() || patch.style().isPresent()) {
            rejectKind();
        }
        return new Ats(ats.id(), ats.offsetModules(), patch.widthModules().orElse(ats.widthModules()),
                patch.label().orElse(ats.label()), patch.marking().orElse(ats.marking()),
                patch.sidesSwapped().orElse(ats.sidesSwapped()), patch.state().orElse(ats.state()),
                patch.phases().orElse(ats.phases()));
    }

    private static Accessory patchAccessory(Accessory accessory, ElementPatch patch) {
        if (patch.poleCount().isPresent() || patch.on().isPresent() || patch.style().isPresent()
                || patch.state().isPresent()) {
            rejectKind();
        }
        AccessoryPhases phases = accessory.phases();
        if (patch.phases().isPresent()) {
            if (!accessory.type().hasPhases()) {
                throw reject(Rejection.INVALID, "phases");
            }
            phases = patch.phases().get() == Phases.THREE ? AccessoryPhases.THREE : AccessoryPhases.ONE;
        }
        return new Accessory(accessory.id(), accessory.offsetModules(),
                patch.widthModules().orElse(accessory.widthModules()), patch.label().orElse(accessory.label()),
                patch.marking().orElse(accessory.marking()), patch.sidesSwapped().orElse(accessory.sidesSwapped()),
                accessory.type(), phases);
    }

    private static Device patchDevice(Device device, ElementPatch patch) {
        if (patch.state().isPresent() || patch.phases().isPresent()) {
            rejectKind();
        }
        int poleCount = patch.poleCount().orElse(device.poles().size());
        if (poleCount < 1) {
            throw reject(Rejection.INVALID, "poles");
        }
        List<Pole> poles = new ArrayList<>(device.poles());
        while (poles.size() > poleCount) {
            poles.remove(poles.size() - 1);
        }
        while (poles.size() < poleCount) {
            poles.add(new Pole(false));
        }
        return new Device(device.id(), device.offsetModules(), patch.widthModules().orElse(device.widthModules()),
                patch.label().orElse(device.label()), patch.marking().orElse(device.marking()),
                patch.sidesSwapped().orElse(device.sidesSwapped()), patch.style().orElse(device.style()),
                patch.on().orElse(device.on()), poles);
    }

    private static Device withSidesSwapped(Device d, boolean swapped) {
        return new Device(d.id(), d.offsetModules(), d.widthModules(), d.label(), d.marking(), swapped, d.style(),
                d.on(), d.poles());
    }

    private static Element withSidesSwapped(Element e, boolean swapped) {
        return switch (e) {
            case Device d -> withSidesSwapped(d, swapped);
            case Ats a -> new Ats(a.id(), a.offsetModules(), a.widthModules(), a.label(), a.marking(), swapped,
                    a.state(), a.phases());
            case Accessory a -> new Accessory(a.id(), a.offsetModules(), a.widthModules(), a.label(), a.marking(),
                    swapped, a.type(), a.phases());
        };
    }

    /** Applies a partial edit; wires on terminals that vanish (poles, coil, ATS or accessory roles) are deleted. */
    public static Command updateElement(String id, ElementPatch patch) {
        return define(content -> {
            Edit.ElementAt at = Edit.elementAt(content, id);
            Rail rail = at.rail();
            Element element = at.element();
            Element next = switch (element) {
                case Ats ats -> patchAts(ats, patch);
                case Accessory accessory -> patchAccessory(accessory, patch);
                case Device device -> patchDevice(device, patch);
            };
            int poleCount = next instanceof Device n ? n.poles().size() : 0;
            if (!next.label().equals(element.label())) {
                Edit.requireText(next.label(), Limits.MAX_LABEL_LENGTH);
            }
            if (!next.marking().equals(element.marking())) {
                Edit.requireText(next.marking(), Limits.MAX_MARKING_LENGTH);
            }
            boolean polesChanged = element instanceof Device d && poleCount != d.poles().size();
            boolean wasCoil = element instanceof Device d && d.hasCoil();
            boolean nowCoil = next instanceof Device d && d.hasCoil();
            if (element instanceof Device old && next instanceof Device now && now.style() != old.style()) {
                Placement.styleChangeProblem(rail, new Device(old.id(), old.offsetModules(), now.widthModules(),
                        old.label(), old.marking(), old.sidesSwapped(), old.style(), old.on(), now.poles()),
                        now.style()).ifPresent(problem -> {
                            throw reject(problem);
                        });
            }
            if (next.widthModules() != element.widthModules() || polesChanged || nowCoil != wasCoil) {
                Placement.checkElementWidth(rail, content.railWidthModules(), element, next.widthModules(),
                        poleCount, nowCoil).ifPresent(error -> {
                            throw reject(error);
                        });
            }
            if (next.equals(element)) {
                return Edit.Done.of(content);
            }
            List<Element> elements = Edit.replaceAt(rail.elements(), at.index(), next);
            if (next.sidesSwapped() != element.sidesSwapped()) {
                // the covered devices of a busbar swap together
                Optional<Busbars.Covering> covering = Busbars.covering(rail, id);
                if (covering.isPresent()) {
                    Set<String> ids = new HashSet<>();
                    covering.get().cover().devices().forEach(dev -> ids.add(dev.id()));
                    List<Element> swapped = new ArrayList<>();
                    for (Element e : elements) {
                        swapped.add(ids.contains(e.id()) && e.sidesSwapped() != next.sidesSwapped()
                                ? withSidesSwapped(e, next.sidesSwapped()) : e);
                    }
                    elements = swapped;
                }
            }
            PanelContent after = Edit.replaceRail(content, at.railIndex(), Edit.withElements(rail, elements));
            Predicate<Endpoint> vanished = null;
            if (element instanceof Device old && (poleCount < old.poles().size() || (wasCoil && !nowCoil))) {
                int kept = poleCount;
                boolean coilKept = nowCoil;
                vanished = e -> e instanceof Endpoint.PoleTerminal p && p.elementId().equals(id)
                        && (p.side() == PoleSide.COIL ? !coilKept : p.poleIndex() >= kept);
            } else if (element instanceof Ats old && next instanceof Ats now && now.phases() != old.phases()) {
                // 3 -> 1 drops the wires on inputs 4-7 and outputs 2-3; 1 -> 3 deletes nothing
                Phases phases = now.phases();
                vanished = e -> e instanceof Endpoint.PoleTerminal p && p.elementId().equals(id)
                        && p.side() != PoleSide.COIL && !atsHasTerminal(phases, p.side(), p.poleIndex());
            } else if (element instanceof Accessory && next instanceof Accessory now) {
                var terminals = now.type().terminals(now.phases());
                vanished = e -> e instanceof Endpoint.PoleTerminal p && p.elementId().equals(id)
                        && p.side() != PoleSide.COIL
                        && !(p.side() == PoleSide.INPUT ? terminals.input() : terminals.output())
                                .contains(p.poleIndex());
            }
            Edit.Done cascade = vanished == null ? Edit.Done.of(after) : Edit.dropWires(after, vanished);
            return Edit.settle(content, cascade.content(), cascade.removedWires());
        });
    }

    /** Whether {@code index} is a terminal an ATS with {@code phases} has on the given side. */
    static boolean atsHasTerminal(Phases phases, PoleSide side, int index) {
        int count = side == PoleSide.INPUT ? Ats.inputCount(phases) : Ats.outputCount(phases);
        return index >= 0 && index < count;
    }

    /** Marks a pole of a device as transit (conducts regardless of the on/off state) or not. */
    public static Command setPoleTransit(String elementId, int poleIndex, boolean transit) {
        return define(content -> {
            Edit.ElementAt at = Edit.elementAt(content, elementId);
            if (!(at.element() instanceof Device device)) {
                throw reject(Rejection.INVALID, "kind");
            }
            if (poleIndex < 0 || poleIndex >= device.poles().size()) {
                throw reject(Rejection.NOT_FOUND, "pole " + poleIndex);
            }
            if (device.poles().get(poleIndex).transit() == transit) {
                return Edit.Done.of(content);
            }
            Device next = new Device(device.id(), device.offsetModules(), device.widthModules(), device.label(),
                    device.marking(), device.sidesSwapped(), device.style(), device.on(),
                    Edit.replaceAt(device.poles(), poleIndex, new Pole(transit)));
            return Edit.Done.of(Edit.replaceRail(content, at.railIndex(),
                    Edit.withElements(at.rail(), Edit.replaceAt(at.rail().elements(), at.index(), next))));
        });
    }

    // ---- remove ----

    /**
     * Deletes an element with the wires attached to it. A busbar covering the device shrinks by one; the anchor
     * passes to the next covered device; a busbar left with fewer than two devices goes away with the wires on its
     * feeds.
     */
    public static Command removeElement(String id) {
        return define(content -> {
            Edit.ElementAt at = Edit.elementAt(content, id);
            Rail rail = at.rail();
            List<RailItem> items = BusbarCoverage.railItems(rail);
            Set<String> droppedBusbars = new HashSet<>();
            List<Busbar> busbars = new ArrayList<>();
            for (Busbar busbar : rail.busbars()) {
                Optional<Busbars.Cover> cover = Busbars.cover(busbar, items);
                boolean contains = cover.isPresent() && cover.get().contains(id);
                if (cover.isEmpty() || (!contains && !busbar.firstElementId().equals(id))) {
                    busbars.add(busbar);
                    continue;
                }
                int count = busbar.count() - 1;
                boolean anchorRemoved = busbar.firstElementId().equals(id);
                Optional<RailItem> anchorNext = anchorRemoved
                        ? cover.get().items().stream().filter(i -> !i.id().equals(id) && i instanceof Device)
                                .findFirst()
                        : Optional.empty();
                if (count >= Limits.MIN_BUSBAR_COUNT && (!anchorRemoved || anchorNext.isPresent())) {
                    busbars.add(new Busbar(busbar.id(), busbar.type(), busbar.colour(),
                            anchorNext.map(RailItem::id).orElse(busbar.firstElementId()), count));
                } else {
                    droppedBusbars.add(busbar.id());
                }
            }
            Rail next = new Rail(rail.id(), rail.spacingTenths(), Edit.removeAt(rail.elements(), at.index()),
                    rail.terminalBlocks(), busbars);
            PanelContent after = Edit.replaceRail(content, at.railIndex(), next);
            Edit.Done cascade = Edit.dropWires(after,
                    e -> (e instanceof Endpoint.PoleTerminal p && p.elementId().equals(id))
                            || (e instanceof Endpoint.BusbarFeed f && droppedBusbars.contains(f.busbarId())));
            return Edit.settle(content, cascade.content(), cascade.removedWires());
        });
    }

    /** Switches an element on the schematic: a device on/off, an ATS A to off to B to A. */
    public static Command toggleElement(String id) {
        return define(content -> {
            Edit.ElementAt at = Edit.elementAt(content, id);
            Element next = switch (at.element()) {
                case Accessory accessory -> throw reject(Rejection.INVALID, "kind");
                case Ats ats -> new Ats(ats.id(), ats.offsetModules(), ats.widthModules(), ats.label(), ats.marking(),
                        ats.sidesSwapped(), switch (ats.state()) {
                            case A -> AtsState.OFF;
                            case OFF -> AtsState.B;
                            case B -> AtsState.A;
                        }, ats.phases());
                case Device d -> new Device(d.id(), d.offsetModules(), d.widthModules(), d.label(), d.marking(),
                        d.sidesSwapped(), d.style(), !d.on(), d.poles());
            };
            return Edit.Done.of(Edit.replaceRail(content, at.railIndex(),
                    Edit.withElements(at.rail(), Edit.replaceAt(at.rail().elements(), at.index(), next))));
        });
    }

    // ---- move and copy ----

    private static Element withOffset(Element e, int offset) {
        return switch (e) {
            case Device d -> new Device(d.id(), offset, d.widthModules(), d.label(), d.marking(), d.sidesSwapped(),
                    d.style(), d.on(), d.poles());
            case Ats a -> new Ats(a.id(), offset, a.widthModules(), a.label(), a.marking(), a.sidesSwapped(),
                    a.state(), a.phases());
            case Accessory a -> new Accessory(a.id(), offset, a.widthModules(), a.label(), a.marking(),
                    a.sidesSwapped(), a.type(), a.phases());
        };
    }

    private static Element withId(Element e, String id, int offset) {
        return switch (e) {
            case Device d -> new Device(id, offset, d.widthModules(), d.label(), d.marking(), d.sidesSwapped(),
                    d.style(), d.on(), d.poles());
            case Ats a -> new Ats(id, offset, a.widthModules(), a.label(), a.marking(), a.sidesSwapped(), a.state(),
                    a.phases());
            case Accessory a -> new Accessory(id, offset, a.widthModules(), a.label(), a.marking(), a.sidesSwapped(),
                    a.type(), a.phases());
        };
    }

    /** Moves an element or rail block within its rail or to another rail; the item id is preserved. */
    public static Command moveItem(String itemId, String targetRailId, int offsetModules) {
        return define(content -> {
            ContentIndex idx = ContentIndex.of(content);
            int targetIndex = Edit.railIndexOf(content, targetRailId);
            Optional<ContentIndex.OnRail<Element>> element = idx.element(itemId);
            Optional<ContentIndex.BlockEntry> block = idx.block(itemId);
            if (element.isEmpty() && block.isEmpty()) {
                throw reject(Rejection.NOT_FOUND, itemId);
            }
            Rail source = element.isPresent() ? element.get().rail() : block.get().rail().orElse(null);
            if (source == null) {
                throw reject(Rejection.INVALID, "row block");
            }
            RailItem item = element.isPresent() ? element.get().item() : block.get().block();
            Rail target = content.rails().get(targetIndex);
            if (source.id().equals(targetRailId) && item.offsetModules() == offsetModules) {
                return Edit.Done.of(content);
            }
            Placement.checkPlacement(target, content.railWidthModules(), itemId, offsetModules,
                    item.widthModules()).ifPresent(error -> {
                        throw reject(error);
                    });
            String sourceId = source.id();
            // a busbar anchored at the moved element travels to the other rail with it
            Busbar anchored = element.isPresent() && !sourceId.equals(targetRailId)
                    ? source.busbars().stream().filter(b -> b.firstElementId().equals(itemId)).findFirst().orElse(null)
                    : null;
            if (anchored != null && target.busbars().size() >= Limits.MAX_BUSBARS_PER_RAIL) {
                throw reject(Rejection.LIMIT, "busbars");
            }
            List<Rail> rails = new ArrayList<>();
            for (Rail rail : content.rails()) {
                if (!rail.id().equals(sourceId) && !rail.id().equals(targetRailId)) {
                    rails.add(rail);
                    continue;
                }
                Rail next = rail;
                if (rail.id().equals(sourceId)) {
                    next = element.isPresent()
                            ? new Rail(next.id(), next.spacingTenths(),
                                    next.elements().stream().filter(e -> !e.id().equals(itemId)).toList(),
                                    next.terminalBlocks(),
                                    anchored != null ? next.busbars().stream().filter(b -> b != anchored).toList()
                                            : next.busbars())
                            : Edit.withBlocks(next,
                                    next.terminalBlocks().stream().filter(b -> !b.id().equals(itemId)).toList());
                }
                if (rail.id().equals(targetRailId)) {
                    next = element.isPresent()
                            ? new Rail(next.id(), next.spacingTenths(),
                                    Edit.append(next.elements(), withOffset(element.get().item(), offsetModules)),
                                    next.terminalBlocks(),
                                    anchored != null ? Edit.append(next.busbars(), anchored) : next.busbars())
                            : Edit.withBlocks(next, Edit.append(next.terminalBlocks(), Edit.withBlockOffset(
                                    block.get().block(), offsetModules)));
                }
                rails.add(Edit.sortedRail(next));
            }
            return Edit.settle(content, Edit.withRails(content, rails), 0);
        });
    }

    /**
     * Copies an element, ATS or terminal block (all settings, the new id, no wires) to the drop place. Rail items go
     * to rails, row blocks to either terminal row; any other zone combination is rejected.
     */
    public static Command copyItem(String itemId, String newId, CopyTarget target, int offsetModules) {
        return define(content -> {
            ContentIndex idx = ContentIndex.of(content);
            Optional<ContentIndex.OnRail<Element>> element = idx.element(itemId);
            Optional<ContentIndex.BlockEntry> block = idx.block(itemId);
            if (element.isEmpty() && block.isEmpty()) {
                throw reject(Rejection.NOT_FOUND, itemId);
            }
            if (element.isPresent()) {
                if (!(target instanceof CopyTarget.OnRail onRail)) {
                    throw reject(Rejection.INVALID, "zone");
                }
                return Edit.unwrap(addElement(onRail.railId(), withId(element.get().item(), newId, offsetModules))
                        .apply(content));
            }
            TerminalBlock source = block.get().block();
            boolean fromRow = block.get().rail().isEmpty();
            if (fromRow != (target instanceof CopyTarget.InRow)) {
                throw reject(Rejection.INVALID, "zone");
            }
            TerminalBlock copy = new TerminalBlock(newId, offsetModules, source.widthModules(),
                    source.terminalCount(), source.colour(), source.label());
            return Edit.unwrap(switch (target) {
                case CopyTarget.InRow inRow -> BlockCommands.addRowBlock(inRow.row(), copy).apply(content);
                case CopyTarget.OnRail onRail -> BlockCommands.addBlock(onRail.railId(), copy).apply(content);
            });
        });
    }
}
