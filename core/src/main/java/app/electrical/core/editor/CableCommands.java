package app.electrical.core.editor;

import static app.electrical.core.editor.Edit.define;
import static app.electrical.core.editor.Edit.reject;

import app.electrical.core.geometry.Layout;
import app.electrical.core.geometry.PanelLayout;
import app.electrical.core.geometry.Pt;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.Limits;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.OutputLoad;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.WireColour;
import app.electrical.core.model.Wire;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Commands on input and output cables, their wires and the cable sides. */
public final class CableCommands {

    private CableCommands() {
    }

    private static void checkCableWires(List<CableWire> wires) {
        if (wires.size() < Limits.MIN_CABLE_WIRES || wires.size() > Limits.MAX_CABLE_WIRES) {
            throw reject(Rejection.LIMIT, "cable wires");
        }
    }

    /** Voltage: more than 0 and at most the maximum, in tenths of a volt. */
    private static void checkVoltage(int tenths) {
        if (tenths <= 0 || tenths > Limits.MAX_VOLTAGE_TENTHS) {
            throw reject(Rejection.INVALID, "voltage");
        }
    }

    private static void checkFrequency(int hundredths) {
        if (hundredths < 0 || hundredths > Limits.MAX_FREQUENCY_HUNDREDTHS) {
            throw reject(Rejection.INVALID, "frequency");
        }
    }

    private static void checkCrossSection(int hundredths) {
        if (hundredths <= 0 || hundredths > Limits.MAX_CABLE_CROSS_SECTION_HUNDREDTHS) {
            throw reject(Rejection.INVALID, "crossSection");
        }
    }

    // ---- sides ----

    /** Sets the side of the input cables. */
    public static Command setInputCableSide(CableSide side) {
        return setCableSides(Optional.of(side), Optional.empty());
    }

    /** Sets the side of the output cables. */
    public static Command setOutputCableSide(CableSide side) {
        return setCableSides(Optional.empty(), Optional.of(side));
    }

    /**
     * Sets the side of the input and/or output cables (one command). Wires with an endpoint on a cable whose side
     * changed get a fresh automatic route (user bends dropped); all other wires are repaired like after any layout
     * change.
     */
    public static Command setCableSides(Optional<CableSide> input, Optional<CableSide> output) {
        return define(content -> {
            CableSide in = input.orElse(content.inputCableSide());
            CableSide out = output.orElse(content.outputCableSide());
            if (in == content.inputCableSide() && out == content.outputCableSide()) {
                return Edit.Done.of(content);
            }
            PanelContent after = Edit.withSides(content, in, out);
            Edit.requireDrawingInRange(after);
            Set<String> moved = new HashSet<>();
            if (in != content.inputCableSide()) {
                content.inputCables().forEach(c -> c.wires().forEach(w -> moved.add(w.id())));
            }
            if (out != content.outputCableSide()) {
                content.outputCables().forEach(c -> c.wires().forEach(w -> moved.add(w.id())));
            }
            Set<String> rerouted = new HashSet<>();
            Set<String> others = new HashSet<>();
            for (Wire w : after.wires()) {
                (touches(w.start(), moved) || touches(w.end(), moved) ? rerouted : others).add(w.id());
            }
            PanelContent repaired = Routes.repairRoutes(content, after, others);
            if (rerouted.isEmpty()) {
                return Edit.Done.of(repaired);
            }
            Layout layout = PanelLayout.compute(repaired);
            List<Wire> wires = new ArrayList<>();
            for (Wire w : repaired.wires()) {
                if (!rerouted.contains(w.id())) {
                    wires.add(w);
                    continue;
                }
                List<Pt> bends = Routes.autoRouteFor(layout, w).orElse(List.of());
                wires.add(new Wire(w.id(), w.colour(), w.crossSection(), w.start(), w.end(), Routes.toBends(bends)));
            }
            return Edit.Done.of(Edit.withWires(repaired, wires));
        });
    }

    private static boolean touches(Endpoint e, Set<String> cableWireIds) {
        return e instanceof Endpoint.CableWireRef w && cableWireIds.contains(w.cableWireId());
    }

    // ---- input cables ----

    public static Command addInputCable(InputCable cable) {
        return define(content -> {
            if (content.inputCables().size() >= Limits.MAX_INPUT_CABLES) {
                throw reject(Rejection.LIMIT, "input cables");
            }
            List<String> ids = new ArrayList<>();
            ids.add(cable.id());
            cable.wires().forEach(w -> ids.add(w.id()));
            Edit.requireFreeIds(content, ids);
            checkVoltage(cable.voltageTenths());
            checkFrequency(cable.frequencyHundredths());
            checkCrossSection(cable.crossSectionHundredths());
            checkCableWires(cable.wires());
            Edit.requireText(cable.label(), Limits.MAX_CABLE_LABEL_LENGTH);
            PanelContent after = Edit.withInputCables(content, Edit.append(content.inputCables(), cable));
            Edit.requireDrawingInRange(after);
            return Edit.settle(content, after, 0);
        });
    }

    public static Command updateInputCable(String id, InputCablePatch patch) {
        return define(content -> {
            int index = -1;
            for (int i = 0; i < content.inputCables().size(); i++) {
                if (content.inputCables().get(i).id().equals(id)) {
                    index = i;
                    break;
                }
            }
            if (index < 0) {
                throw reject(Rejection.NOT_FOUND, id);
            }
            InputCable cable = content.inputCables().get(index);
            InputCable next = new InputCable(id, patch.label().orElse(cable.label()),
                    patch.voltageTenths().orElse(cable.voltageTenths()),
                    patch.frequencyHundredths().orElse(cable.frequencyHundredths()),
                    patch.crossSectionHundredths().orElse(cable.crossSectionHundredths()), cable.wires());
            if (!next.label().equals(cable.label())) {
                Edit.requireText(next.label(), Limits.MAX_CABLE_LABEL_LENGTH);
            }
            if (next.voltageTenths() != cable.voltageTenths()) {
                checkVoltage(next.voltageTenths());
            }
            if (next.frequencyHundredths() != cable.frequencyHundredths()) {
                checkFrequency(next.frequencyHundredths());
            }
            if (next.crossSectionHundredths() != cable.crossSectionHundredths()) {
                checkCrossSection(next.crossSectionHundredths());
            }
            if (next.equals(cable)) {
                return Edit.Done.of(content);
            }
            return Edit.Done.of(Edit.withInputCables(content, Edit.replaceAt(content.inputCables(), index, next)));
        });
    }

    /** Deletes an input cable (never the last one) with the wires attached to its wires. */
    public static Command removeInputCable(String id) {
        return define(content -> {
            InputCable cable = content.inputCables().stream().filter(c -> c.id().equals(id)).findFirst()
                    .orElseThrow(() -> reject(Rejection.NOT_FOUND, id));
            if (content.inputCables().size() <= 1) {
                throw reject(Rejection.LAST_INPUT_CABLE);
            }
            PanelContent after = Edit.withInputCables(content,
                    content.inputCables().stream().filter(c -> !c.id().equals(id)).toList());
            Edit.Done cascade = Edit.dropWires(after, Edit.onCableWires(wireIds(cable.wires())));
            return Edit.settle(content, cascade.content(), cascade.removedWires());
        });
    }

    private static Set<String> wireIds(List<CableWire> wires) {
        Set<String> ids = new HashSet<>();
        wires.forEach(w -> ids.add(w.id()));
        return ids;
    }

    // ---- output cables ----

    public static Command addOutputCable(OutputCable cable) {
        return define(content -> {
            if (content.outputCables().size() >= Limits.MAX_OUTPUT_CABLES) {
                throw reject(Rejection.LIMIT, "output cables");
            }
            List<String> ids = new ArrayList<>();
            ids.add(cable.id());
            cable.wires().forEach(w -> ids.add(w.id()));
            Edit.requireFreeIds(content, ids);
            Edit.requireText(cable.description(), Limits.MAX_DESCRIPTION_LENGTH);
            Edit.requireText(cable.label(), Limits.MAX_CABLE_LABEL_LENGTH);
            checkCableWires(cable.wires());
            PanelContent after = Edit.withOutputCables(content, Edit.append(content.outputCables(), cable));
            Edit.requireDrawingInRange(after);
            return Edit.settle(content, after, 0);
        });
    }

    private static int outputIndex(PanelContent content, String id) {
        for (int i = 0; i < content.outputCables().size(); i++) {
            if (content.outputCables().get(i).id().equals(id)) {
                return i;
            }
        }
        throw reject(Rejection.NOT_FOUND, id);
    }

    /** Edits the description and/or the mark of an output cable; an absent value stays. */
    public static Command updateOutputCable(String id, Optional<String> description, Optional<String> label) {
        return define(content -> {
            int index = outputIndex(content, id);
            OutputCable cable = content.outputCables().get(index);
            String newDescription = description.orElse(cable.description());
            String newLabel = label.orElse(cable.label());
            if (newDescription.equals(cable.description()) && newLabel.equals(cable.label())) {
                return Edit.Done.of(content);
            }
            if (!newDescription.equals(cable.description())) {
                Edit.requireText(newDescription, Limits.MAX_DESCRIPTION_LENGTH);
            }
            if (!newLabel.equals(cable.label())) {
                Edit.requireText(newLabel, Limits.MAX_CABLE_LABEL_LENGTH);
            }
            OutputCable next = new OutputCable(id, newLabel, newDescription, cable.load(), cable.wires());
            return Edit.Done.of(Edit.withOutputCables(content, Edit.replaceAt(content.outputCables(), index, next)));
        });
    }

    /** Sets what an output cable feeds (icon only): one undoable command; no layout effect. */
    public static Command setOutputLoad(String cableId, OutputLoad load) {
        return define(content -> {
            int index = outputIndex(content, cableId);
            OutputCable cable = content.outputCables().get(index);
            if (cable.load() == load) {
                return Edit.Done.of(content);
            }
            OutputCable next = new OutputCable(cableId, cable.label(), cable.description(), load, cable.wires());
            return Edit.Done.of(Edit.withOutputCables(content, Edit.replaceAt(content.outputCables(), index, next)));
        });
    }

    public static Command removeOutputCable(String id) {
        return define(content -> {
            int index = outputIndex(content, id);
            OutputCable cable = content.outputCables().get(index);
            PanelContent after = Edit.withOutputCables(content, Edit.removeAt(content.outputCables(), index));
            Edit.Done cascade = Edit.dropWires(after, Edit.onCableWires(wireIds(cable.wires())));
            return Edit.settle(content, cascade.content(), cascade.removedWires());
        });
    }

    // ---- cable wires ----

    /** The cable a wire belongs to, input or output. */
    private record CableAt(boolean input, int index, List<CableWire> wires) {
    }

    private static CableAt cableOfWire(PanelContent content, String wireId) {
        for (int i = 0; i < content.inputCables().size(); i++) {
            InputCable c = content.inputCables().get(i);
            if (c.wires().stream().anyMatch(w -> w.id().equals(wireId))) {
                return new CableAt(true, i, c.wires());
            }
        }
        for (int i = 0; i < content.outputCables().size(); i++) {
            OutputCable c = content.outputCables().get(i);
            if (c.wires().stream().anyMatch(w -> w.id().equals(wireId))) {
                return new CableAt(false, i, c.wires());
            }
        }
        throw reject(Rejection.NOT_FOUND, wireId);
    }

    private static PanelContent withCableWires(PanelContent content, CableAt at, List<CableWire> wires) {
        if (at.input()) {
            InputCable c = content.inputCables().get(at.index());
            return Edit.withInputCables(content, Edit.replaceAt(content.inputCables(), at.index(),
                    new InputCable(c.id(), c.label(), c.voltageTenths(), c.frequencyHundredths(),
                            c.crossSectionHundredths(), wires)));
        }
        OutputCable c = content.outputCables().get(at.index());
        return Edit.withOutputCables(content, Edit.replaceAt(content.outputCables(), at.index(),
                new OutputCable(c.id(), c.label(), c.description(), c.load(), wires)));
    }

    /** Appends a wire to a cable (existing wire positions stay unchanged). */
    public static Command addCableWire(String cableId, CableWire wire) {
        return define(content -> {
            Optional<InputCable> input = content.inputCables().stream().filter(c -> c.id().equals(cableId))
                    .findFirst();
            Optional<OutputCable> output = content.outputCables().stream().filter(c -> c.id().equals(cableId))
                    .findFirst();
            if (input.isEmpty() && output.isEmpty()) {
                throw reject(Rejection.NOT_FOUND, cableId);
            }
            List<CableWire> current = input.isPresent() ? input.get().wires() : output.get().wires();
            if (current.size() >= Limits.MAX_CABLE_WIRES) {
                throw reject(Rejection.LIMIT, "cable wires");
            }
            Edit.requireFreeId(content, wire.id());
            CableAt at = input.isPresent()
                    ? new CableAt(true, content.inputCables().indexOf(input.get()), current)
                    : new CableAt(false, content.outputCables().indexOf(output.get()), current);
            PanelContent after = withCableWires(content, at, Edit.append(current, wire));
            Edit.requireDrawingInRange(after);
            return Edit.settle(content, after, 0);
        });
    }

    /** Deletes a cable wire (never the last one of its cable) with the panel wires attached to it. */
    public static Command removeCableWire(String wireId) {
        return define(content -> {
            CableAt at = cableOfWire(content, wireId);
            if (at.wires().size() <= 1) {
                throw reject(Rejection.LAST_CABLE_WIRE);
            }
            PanelContent after = withCableWires(content, at,
                    at.wires().stream().filter(w -> !w.id().equals(wireId)).toList());
            Edit.Done cascade = Edit.dropWires(after, Edit.onCableWires(Set.of(wireId)));
            return Edit.settle(content, cascade.content(), cascade.removedWires());
        });
    }

    public static Command setCableWireColour(String wireId, WireColour colour) {
        return define(content -> {
            CableAt at = cableOfWire(content, wireId);
            CableWire wire = at.wires().stream().filter(w -> w.id().equals(wireId)).findFirst().orElseThrow();
            if (wire.colour() == colour) {
                return Edit.Done.of(content);
            }
            return Edit.Done.of(withCableWires(content, at, at.wires().stream()
                    .map(w -> w.id().equals(wireId) ? new CableWire(wireId, colour) : w).toList()));
        });
    }
}
