package app.electrical.core.geometry;

import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.CableSide;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.OutputLoad;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.WireColour;
import app.electrical.core.support.Panels;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * Cable placement and sheet size. Expected numbers come from panel-domain "Drawing geometry" and were cross-checked
 * against {@code shared/fixtures/print-schematic.svg} (a 40-module panel, 3 rails, inputs on top, outputs at the bottom).
 */
class PanelLayoutTest {

    private static InputCable input(int cableId, int firstWire, int wires) {
        return new InputCable(id(cableId), "", 2300, 5000, 400, wires(firstWire, wires));
    }

    private static OutputCable output(int cableId, int firstWire, int wires) {
        return new OutputCable(id(cableId), "", "", OutputLoad.SOCKET, wires(firstWire, wires));
    }

    private static List<CableWire> wires(int first, int count) {
        return IntStream.range(0, count).mapToObj(i -> new CableWire(id(first + i), WireColour.BROWN)).toList();
    }

    private static PanelContent content(int railWidth, CableSide in, CableSide out, List<InputCable> inputs,
                                        List<OutputCable> outputs, Rail... rails) {
        return new PanelContent(railWidth, in, out, inputs, outputs, List.of(), List.of(), List.of(rails), List.of());
    }

    private static Rail emptyRail(int n) {
        return Panels.rail(n);
    }

    @Test
    void matchesThePrintFixtureSheet() {
        PanelContent c = content(40, CableSide.TOP, CableSide.BOTTOM,
                List.of(input(900, 1, 2), input(901, 10, 1)), List.of(output(902, 20, 1), output(903, 30, 1)),
                emptyRail(1), emptyRail(2), emptyRail(3));

        Layout layout = PanelLayout.compute(c);

        assertThat(layout.width()).isEqualTo(7400);
        assertThat(layout.height()).isEqualTo(6800);
        assertThat(layout.topRowY()).isEqualTo(450);
        assertThat(layout.railsTop()).isEqualTo(850);
        assertThat(layout.bottomRowY()).isEqualTo(5950);
        assertThat(layout.bandTop()).isEqualTo(6350);
        assertThat(layout.rails()).extracting(RailBox::y).containsExactly(2175, 3675, 5175);
        assertThat(layout.rails()).extracting(RailBox::cy).containsExactly(2350, 3850, 5350);
        assertThat(layout.rails().get(0)).extracting(RailBox::x, RailBox::w, RailBox::h).containsExactly(200, 7000, 350);
        assertThat(layout.cableBoxes()).extracting(b -> List.of(b.x(), b.y(), b.w(), b.h()))
                .containsExactly(List.of(50, 50, 150, 250), List.of(300, 50, 100, 250),
                        List.of(200, 6350, 100, 250), List.of(400, 6350, 100, 250));
        assertThat(layout.cableWires().get(id(1)).pt()).isEqualTo(new Pt(100, 300));
        assertThat(layout.cableWires().get(id(2)).pt()).isEqualTo(new Pt(150, 300));
        assertThat(layout.cableWires().get(id(10)).pt()).isEqualTo(new Pt(350, 300));
        assertThat(layout.cableWires().get(id(20)).pt()).isEqualTo(new Pt(250, 6350));
        assertThat(layout.cableWires().get(id(30)).pt()).isEqualTo(new Pt(450, 6350));
    }

    @Test
    void aNewPanelHasTheDefaultTopLayout() {
        Layout layout = PanelLayout.compute(Panels.base());

        assertThat(layout.topRowY()).isEqualTo(450);
        assertThat(layout.railsTop()).isEqualTo(850);
        assertThat(layout.width()).isEqualTo(10900);
        // no rails: the rails area is empty, the bottom row follows the rails top; no bottom cables
        assertThat(layout.bottomRowY()).isEqualTo(1000);
        assertThat(layout.height()).isEqualTo(1000 + 250 + 200);
    }

    @Test
    void outputsOnTheInputSideAreRightAlignedInTheZoneAfterTheInputs() {
        PanelContent c = content(60, CableSide.TOP, CableSide.TOP, List.of(input(900, 1, 2)),
                List.of(output(901, 10, 4), output(902, 20, 4), output(903, 30, 4)));

        Layout layout = PanelLayout.compute(c);

        assertThat(layout.cableBoxes()).extracting(CableBox::x).containsExactly(50, 9750, 10100, 10450);
        assertThat(layout.cableBoxes().get(3).x() + layout.cableBoxes().get(3).w()).isEqualTo(200 + 60 * 175);
        assertThat(layout.cableBoxes()).extracting(CableBox::y).containsOnly(50);
    }

    @Test
    void outputsWrapToTheNextLineWhenTheZoneIsFull() {
        List<OutputCable> outputs = new ArrayList<>();
        for (int i = 0; i < 53; i++) {
            outputs.add(output(1000 + i, 2000 + i, 1));
        }
        PanelContent c = content(60, CableSide.TOP, CableSide.TOP, List.of(input(900, 1, 2)), outputs);

        Layout layout = PanelLayout.compute(c);

        List<CableBox> outs = layout.cableBoxes().stream().filter(b -> b.kind() == CableKind.OUTPUT).toList();
        assertThat(outs.stream().filter(b -> b.line() == 0)).hasSize(52);
        CableBox wrapped = outs.get(52);
        assertThat(wrapped.line()).isEqualTo(1);
        // the lone box of the second line is right-aligned to the rail end and sits one line further in
        assertThat(wrapped.x() + wrapped.w()).isEqualTo(10700);
        assertThat(wrapped.y()).isEqualTo(50 + 250 + 150);
        // two lines of cables: the top terminal row follows the band depth 2 x 250 + 150
        assertThat(layout.topRowY()).isEqualTo(50 + 650 + 150);
    }

    @Test
    void inputsWrapBeforeTheyPassHalfTheSheetWidth() {
        List<InputCable> inputs = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            inputs.add(input(900 + i, 100 + 10 * i, 4));
        }
        PanelContent c = content(60, CableSide.TOP, CableSide.BOTTOM, inputs, List.of());

        Layout layout = PanelLayout.compute(c);

        // limit = floor(10900 / 2) = 5450; box 14 ends at 5200, box 15 would end at 5550
        assertThat(layout.cableBoxes().get(14).line()).isEqualTo(0);
        assertThat(layout.cableBoxes().get(14).x()).isEqualTo(50 + 350 * 14);
        CableBox wrapped = layout.cableBoxes().get(15);
        assertThat(wrapped.line()).isEqualTo(1);
        assertThat(wrapped.x()).isEqualTo(50);
        assertThat(wrapped.y()).isEqualTo(50 + 250 + 150);
    }

    @Test
    void leftInputsAndRightOutputsStandInColumns() {
        PanelContent c = content(60, CableSide.LEFT, CableSide.RIGHT, List.of(input(900, 1, 4)),
                List.of(output(901, 10, 2)));

        Layout layout = PanelLayout.compute(c);

        assertThat(layout.railsLeft()).isEqualTo(50 + 250 + 150);
        CableBox in = layout.cableBoxes().get(0);
        assertThat(in).extracting(CableBox::x, CableBox::y, CableBox::w, CableBox::h).containsExactly(50, 50, 250, 250);
        // wire points on the right edge, 5 mm pitch from the box top
        assertThat(layout.cableWires().get(id(1)).pt()).isEqualTo(new Pt(300, 100));
        assertThat(layout.cableWires().get(id(4)).pt()).isEqualTo(new Pt(300, 250));
        CableBox out = layout.cableBoxes().get(1);
        // outputs start level with the sheet content (no top cables): y = SHEET_INSET
        assertThat(out).extracting(CableBox::x, CableBox::y, CableBox::w, CableBox::h)
                .containsExactly(450 + 10500 + 150, 50, 250, 150);
        assertThat(layout.cableWires().get(id(10)).pt()).isEqualTo(new Pt(11100, 100));
        assertThat(layout.width()).isEqualTo(450 + 10500 + 150 + 250 + 200);
    }

    @Test
    void bothKindsOnOneSideShareTheColumnInputsFirst() {
        PanelContent c = content(60, CableSide.LEFT, CableSide.LEFT, List.of(input(900, 1, 4)),
                List.of(output(901, 10, 2)));

        Layout layout = PanelLayout.compute(c);

        assertThat(layout.cableBoxes().get(0).y()).isEqualTo(50);
        // the first output follows the inputs by CABLE_GAP: 50 + 250 + 100
        assertThat(layout.cableBoxes().get(1).y()).isEqualTo(400);
        assertThat(layout.cableBoxes().get(1).x()).isEqualTo(50);
    }

    @Test
    void bottomCablesStandAtTheSheetEdgeWithTheirWiresUp() {
        PanelContent c = content(60, CableSide.TOP, CableSide.BOTTOM, List.of(input(900, 1, 2)),
                List.of(output(901, 10, 2)), emptyRail(1));

        Layout layout = PanelLayout.compute(c);

        CableBox out = layout.cableBoxes().get(1);
        assertThat(out.y()).isEqualTo(layout.bandTop());
        assertThat(layout.cableWires().get(id(10)).pt().y()).isEqualTo(layout.bandTop());
        assertThat(layout.height()).isEqualTo(layout.bandTop() + 250 + 200);
        assertThat(Terminals.cableWireDirection(CableSide.BOTTOM)).isEqualTo(Direction.UP);
        assertThat(Terminals.cableWireDirection(CableSide.TOP)).isEqualTo(Direction.DOWN);
        assertThat(Terminals.cableWireDirection(CableSide.LEFT)).isEqualTo(Direction.RIGHT);
        assertThat(Terminals.cableWireDirection(CableSide.RIGHT)).isEqualTo(Direction.LEFT);
    }

    @Test
    void anOutputCableLoadSelectsTheIcon() {
        OutputCable lighting = new OutputCable(id(901), "", "", OutputLoad.LIGHTING, wires(10, 1));
        PanelContent c = content(60, CableSide.TOP, CableSide.BOTTOM, List.of(input(900, 1, 1)),
                List.of(output(902, 20, 1), lighting));

        Layout layout = PanelLayout.compute(c);

        assertThat(layout.cableBoxes()).extracting(CableBox::icon)
                .containsExactly(CableIcon.FLASH, CableIcon.SOCKET, CableIcon.LIGHTING);
    }

    @Test
    void railSpacingIsCentreToCentreFromThePreviousRail() {
        Rail wide = new Rail(id(5001), 2500, List.of(), List.of(), List.of());
        Rail next = new Rail(id(5002), 1000, List.of(), List.of(), List.of());
        PanelContent c = content(60, CableSide.TOP, CableSide.BOTTOM, List.of(input(900, 1, 2)), List.of(), wide, next);

        Layout layout = PanelLayout.compute(c);

        assertThat(layout.rails()).extracting(RailBox::cy).containsExactly(850 + 2500, 850 + 2500 + 1000);
        assertThat(layout.bottomRowY()).isEqualTo(850 + 3500 + 450 + 150);
    }
}
