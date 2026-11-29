package app.electrical.core.editor;

import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Phases;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.Row;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The toolbar and add-element dialog actions: each plans one command with creation defaults, a fresh id and the
 * history label (a message key shared with the web locale files). The command is a rejecting one
 * ({@link Rejection#NO_ROOM}) when the target has no free place.
 */
public final class Actions {

    /**
     * A planned action.
     *
     * @param created the item to select after the command succeeded (empty for removals)
     * @param label   message key of the history entry
     */
    public record Planned(Optional<ItemRef> created, Command command, String label) {
    }

    private final IdSupplier ids;

    public Actions(IdSupplier ids) {
        this.ids = Objects.requireNonNull(ids);
    }

    /**
     * The rail new items go to: the selected rail, the rail of the selected element, busbar or rail block, else the
     * first rail; empty when the panel has no rail.
     */
    public static Optional<Rail> targetRail(PanelContent content, Optional<ItemRef> selection) {
        ContentIndex index = ContentIndex.of(content);
        Optional<Rail> first = content.rails().isEmpty() ? Optional.empty() : Optional.of(content.rails().get(0));
        if (selection.isEmpty()) {
            return first;
        }
        ItemRef ref = selection.get();
        return switch (ref.kind()) {
            case RAIL -> index.rail(ref.id()).map(ContentIndex.OnRail::item);
            case ELEMENT -> index.element(ref.id()).map(ContentIndex.OnRail::rail);
            case BUSBAR -> index.busbar(ref.id()).map(ContentIndex.OnRail::rail);
            case BLOCK -> index.block(ref.id()).flatMap(b -> b.rail()).or(() -> first);
            default -> first;
        };
    }

    private static Planned noRoom(String label) {
        return new Planned(Optional.empty(), Command.rejecting(Rejection.NO_ROOM), label);
    }

    public Planned addRail() {
        String id = ids.next();
        return new Planned(Optional.of(new ItemRef(ItemRef.Kind.RAIL, id)), RailCommands.addRail(id),
                "editor.history.addRail");
    }

    public Planned addDevice(PanelContent content, Rail rail, DeviceStyle style, Phases mode) {
        String label = deviceLabel(style);
        int width = Creation.deviceDefaults(style, mode).widthModules();
        OptionalInt offset = Placement.firstFreeOffset(rail, content.railWidthModules(), width);
        if (offset.isEmpty()) {
            return noRoom(label);
        }
        String id = ids.next();
        return new Planned(Optional.of(new ItemRef(ItemRef.Kind.ELEMENT, id)),
                ElementCommands.addElement(rail.id(), Creation.newDevice(style, id, offset.getAsInt(), mode)), label);
    }

    public Planned addAccessory(PanelContent content, Rail rail, AccessoryType type, Phases mode) {
        String label = switch (type) {
            case SPD -> "editor.history.addSpd";
            case SOCKET -> "editor.history.addSocket";
            case LAMP -> "editor.history.addLamp";
        };
        int width = Creation.accessoryDefaultWidth(type, Creation.accessoryPhases(type, mode));
        OptionalInt offset = Placement.firstFreeOffset(rail, content.railWidthModules(), width);
        if (offset.isEmpty()) {
            return noRoom(label);
        }
        String id = ids.next();
        return new Planned(Optional.of(new ItemRef(ItemRef.Kind.ELEMENT, id)),
                ElementCommands.addElement(rail.id(), Creation.newAccessory(type, id, offset.getAsInt(), mode)),
                label);
    }

    public Planned addAts(PanelContent content, Rail rail, Phases mode) {
        String label = "editor.history.addAts";
        OptionalInt offset = Placement.firstFreeOffset(rail, content.railWidthModules(),
                Creation.atsDefaultWidth(mode));
        if (offset.isEmpty()) {
            return noRoom(label);
        }
        String id = ids.next();
        return new Planned(Optional.of(new ItemRef(ItemRef.Kind.ELEMENT, id)),
                ElementCommands.addElement(rail.id(), Creation.newAts(id, offset.getAsInt(), mode)), label);
    }

    public Planned addRailBlock(PanelContent content, Rail rail) {
        String label = "editor.history.addBlock";
        OptionalInt offset = Placement.firstFreeOffset(rail, content.railWidthModules(), Creation.NEW_BLOCK_WIDTH);
        if (offset.isEmpty()) {
            return noRoom(label);
        }
        String id = ids.next();
        return new Planned(Optional.of(new ItemRef(ItemRef.Kind.BLOCK, id)),
                BlockCommands.addBlock(rail.id(), Creation.newRailBlock(id, offset.getAsInt())), label);
    }

    public Planned addRowBlock(PanelContent content, Row row) {
        String label = row == Row.TOP ? "editor.history.addRowBlockTop" : "editor.history.addRowBlockBottom";
        OptionalInt offset = Placement.firstFreeRowOffset(content.row(row), content.railWidthModules(),
                Creation.newRowBlock("", 0).widthModules());
        if (offset.isEmpty()) {
            return new Planned(Optional.empty(), Command.rejecting(Rejection.ROW_NO_ROOM), label);
        }
        String id = ids.next();
        return new Planned(Optional.of(new ItemRef(ItemRef.Kind.BLOCK, id)),
                BlockCommands.addRowBlock(row, Creation.newRowBlock(id, offset.getAsInt())), label);
    }

    /** A busbar of {@code type} anchored at the device {@code anchorId} (the selected device). */
    public Planned addBusbar(BusbarType type, String anchorId) {
        String id = ids.next();
        String label = switch (type) {
            case L -> "editor.history.addBusbarL";
            case LN -> "editor.history.addBusbarLN";
            case L3 -> "editor.history.addBusbarL3";
            case L3N -> "editor.history.addBusbarL3N";
        };
        return new Planned(Optional.of(new ItemRef(ItemRef.Kind.BUSBAR, id)),
                BusbarCommands.addBusbar(id, type, anchorId), label);
    }

    public Planned addInputCable() {
        String id = ids.next();
        return new Planned(Optional.of(new ItemRef(ItemRef.Kind.INPUT_CABLE, id)),
                CableCommands.addInputCable(Creation.newInputCable(id, ids.next(), ids.next())),
                "editor.history.addInputCable");
    }

    public Planned addOutputCable() {
        String id = ids.next();
        return new Planned(Optional.of(new ItemRef(ItemRef.Kind.OUTPUT_CABLE, id)),
                CableCommands.addOutputCable(Creation.newOutputCable(id, ids.next(), ids.next())),
                "editor.history.addOutputCable");
    }

    /** Deletes the selected item (with its attached wires). */
    public static Planned remove(ItemRef ref) {
        String id = ref.id();
        return switch (ref.kind()) {
            case RAIL -> removal(RailCommands.removeRail(id), "editor.history.removeRail");
            case ELEMENT -> removal(ElementCommands.removeElement(id), "editor.history.removeElement");
            case BLOCK -> removal(BlockCommands.removeBlock(id), "editor.history.removeBlock");
            case BUSBAR -> removal(BusbarCommands.removeBusbar(id), "editor.history.removeBusbar");
            case INPUT_CABLE -> removal(CableCommands.removeInputCable(id), "editor.history.removeInputCable");
            case OUTPUT_CABLE -> removal(CableCommands.removeOutputCable(id), "editor.history.removeOutputCable");
            case CABLE_WIRE -> removal(CableCommands.removeCableWire(id), "editor.history.removeCableWire");
            case WIRE -> removal(WireCommands.removeWire(id), "editor.history.removeWire");
        };
    }

    private static Planned removal(Command command, String label) {
        return new Planned(Optional.empty(), command, label);
    }

    private static String deviceLabel(DeviceStyle style) {
        return switch (style) {
            case BREAKER -> "editor.history.addBreaker";
            case RCD -> "editor.history.addRcd";
            case VOLTAGE_RELAY -> "editor.history.addVoltageRelay";
            case RCBO -> "editor.history.addRcbo";
            case SWITCH -> "editor.history.addSwitch";
            case CONTACTOR -> "editor.history.addContactor";
            case IMPULSE_RELAY -> "editor.history.addImpulseRelay";
        };
    }
}
