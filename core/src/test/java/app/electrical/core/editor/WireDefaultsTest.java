package app.electrical.core.editor;

import static app.electrical.core.editor.EditorFixtures.block;
import static app.electrical.core.editor.EditorFixtures.busbar;
import static app.electrical.core.editor.EditorFixtures.content;
import static app.electrical.core.editor.EditorFixtures.cw;
import static app.electrical.core.editor.EditorFixtures.dev;
import static app.electrical.core.editor.EditorFixtures.feed;
import static app.electrical.core.editor.EditorFixtures.in;
import static app.electrical.core.editor.EditorFixtures.out;
import static app.electrical.core.editor.EditorFixtures.rail;
import static app.electrical.core.editor.EditorFixtures.rowBlock;
import static app.electrical.core.editor.EditorFixtures.term;
import static app.electrical.core.editor.EditorFixtures.withRails;
import static app.electrical.core.editor.EditorFixtures.withRows;
import static app.electrical.core.editor.EditorFixtures.withWires;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.BusbarType;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The default colour of a new wire from its start contact. */
class WireDefaultsTest {

    private static Wire coloured(int n, Endpoint start, Endpoint end, WireColour colour) {
        return new Wire(id(n), colour, CrossSection.MM2_2_5, start, end, List.of());
    }

    /** C1 wires 2 brown, 3 blue; O1 wire 5 black; E20 (2 poles) and a grey block 40 on one rail. */
    private static PanelContent scene() {
        PanelContent c = withRails(content(), rail(10, 150, List.of(dev(20, 0, 2, 2), dev(21, 2, 1, 1)),
                List.of(block(40, 5, 2)), List.of(busbar(60, BusbarType.L3N, 20, 2))));
        InputCable in = new InputCable(id(1), "", 2300, 5000, 400,
                List.of(new CableWire(id(2), WireColour.BROWN), new CableWire(id(3), WireColour.BLUE)));
        c = Edit.withInputCables(c, List.of(in));
        return Edit.withOutputCables(c, List.of(EditorFixtures.outputCable(4, 5)));
    }

    private static PanelContent wired(Wire... wires) {
        return withWires(scene(), List.of(wires));
    }

    @Test
    void aCableWireContactGivesTheColourOfThatWire() {
        assertThat(WireDefaults.defaultWireColour(scene(), cw(2), WireColour.RED)).isEqualTo(WireColour.BROWN);
        assertThat(WireDefaults.defaultWireColour(scene(), cw(3), WireColour.RED)).isEqualTo(WireColour.BLUE);
    }

    @Test
    void anOutputCableWireGivesItsColourToo() {
        assertThat(WireDefaults.defaultWireColour(scene(), cw(5), WireColour.RED)).isEqualTo(WireColour.BLACK);
    }

    @Test
    void anUnknownCableWireFallsBackToTheToolbarColour() {
        assertThat(WireDefaults.defaultWireColour(scene(), cw(99), WireColour.RED)).isEqualTo(WireColour.RED);
    }

    @Test
    void aPoleOrTerminalWithNoWireFallsBackToTheToolbarColour() {
        assertThat(WireDefaults.defaultWireColour(scene(), in(20, 0), WireColour.GREEN_YELLOW)).isEqualTo(WireColour.GREEN_YELLOW);
        assertThat(WireDefaults.defaultWireColour(scene(), term(40, 1), WireColour.BLUE)).isEqualTo(WireColour.BLUE);
    }

    @Test
    void aPoleTakesTheColourOfAWireAttachedToItAsStartOrAsEnd() {
        PanelContent asStart = wired(coloured(30, in(20, 0), cw(2), WireColour.RED));
        PanelContent asEnd = wired(coloured(30, cw(2), in(20, 0), WireColour.GREEN_YELLOW));
        assertThat(WireDefaults.defaultWireColour(asStart, in(20, 0), WireColour.BLUE)).isEqualTo(WireColour.RED);
        assertThat(WireDefaults.defaultWireColour(asEnd, in(20, 0), WireColour.BLUE)).isEqualTo(WireColour.GREEN_YELLOW);
    }

    @Test
    void aTerminalTakesTheColourOfAWireAttachedToItButNotOfAnotherContactOfTheBar() {
        PanelContent w = wired(coloured(30, cw(2), term(40, 1), WireColour.RED));
        assertThat(WireDefaults.defaultWireColour(w, term(40, 1), WireColour.BLUE)).isEqualTo(WireColour.RED);
        assertThat(WireDefaults.defaultWireColour(w, term(40, 0), WireColour.BLUE)).isEqualTo(WireColour.BLUE);
    }

    @Test
    void withSeveralWiresTheFirstInDrawOrderWins() {
        Wire first = coloured(30, cw(2), term(40, 0), WireColour.GREEN_YELLOW);
        Wire second = coloured(31, cw(3), term(40, 0), WireColour.RED);
        assertThat(WireDefaults.defaultWireColour(wired(first, second), term(40, 0), WireColour.BLUE)).isEqualTo(WireColour.GREEN_YELLOW);
        assertThat(WireDefaults.defaultWireColour(wired(second, first), term(40, 0), WireColour.BLUE)).isEqualTo(WireColour.RED);
    }

    @Test
    void theInputAndTheOutputOfOnePoleAreDifferentContacts() {
        PanelContent w = wired(coloured(30, cw(2), in(20, 0), WireColour.RED));
        assertThat(WireDefaults.defaultWireColour(w, out(20, 0), WireColour.BLUE)).isEqualTo(WireColour.BLUE);
        assertThat(WireDefaults.defaultWireColour(w, in(20, 1), WireColour.BLUE)).isEqualTo(WireColour.BLUE);
    }

    @Test
    void aCcolouredRailBlockGivesItsColourEvenWhenAWireIsAttached() {
        PanelContent c = withRails(content(), rail(10, 150, List.of(),
                List.of(new TerminalBlock(id(40), 0, 1, 2, ItemColour.GREEN_YELLOW, "")), List.of()));
        assertThat(WireDefaults.defaultWireColour(c, term(40, 0), WireColour.RED)).isEqualTo(WireColour.GREEN_YELLOW);
        PanelContent withWire = withWires(c, List.of(coloured(30, cw(2), term(40, 0), WireColour.BLACK)));
        assertThat(WireDefaults.defaultWireColour(withWire, term(40, 0), WireColour.RED)).isEqualTo(WireColour.GREEN_YELLOW);
    }

    @Test
    void aColouredRowBlockGivesItsColourAndAGreyOneFallsThrough() {
        TerminalBlock blue = new TerminalBlock(id(50), 0, 1, 2, ItemColour.BLUE, "");
        PanelContent c = withRows(content(), List.of(blue), List.of(rowBlock(51, 0, 2)));
        assertThat(WireDefaults.defaultWireColour(c, term(50, 0), WireColour.RED)).isEqualTo(WireColour.BLUE);
        assertThat(WireDefaults.defaultWireColour(c, term(51, 0), WireColour.RED)).isEqualTo(WireColour.RED);
    }

    @Test
    void anExplicitGreyBlockColourIsAWireColourAndWinsOverTheDefault() {
        TerminalBlock grey = new TerminalBlock(id(40), 0, 1, 2, ItemColour.GREY, "");
        PanelContent c = withRails(content(), rail(10, 150, List.of(), List.of(grey), List.of()));
        assertThat(WireDefaults.defaultWireColour(c, term(40, 0), WireColour.RED)).isEqualTo(WireColour.GREY);
    }

    @ParameterizedTest
    @CsvSource({"0,BROWN", "1,BLUE", "2,BLACK", "3,GREY"})
    void aFeedGivesItsRoleColourRegardlessOfTheToolbarColour(int role, WireColour colour) {
        assertThat(WireDefaults.feedColour(role)).isEqualTo(colour);
        assertThat(WireDefaults.defaultWireColour(scene(), feed(60, role), WireColour.RED)).isEqualTo(colour);
    }

    @Test
    void anUnknownFeedRoleFallsBackToBrownNotTheToolbarColour() {
        assertThat(WireDefaults.feedColour(9)).isEqualTo(WireColour.BROWN);
        assertThat(WireDefaults.defaultWireColour(scene(), feed(60, 9), WireColour.RED)).isEqualTo(WireColour.BROWN);
    }

    @Test
    void aFeedWinsOverTheColourOfAWireAlreadyAttachedToIt() {
        PanelContent redOnFeed = wired(coloured(40, cw(2), feed(60, 0), WireColour.RED));
        assertThat(WireDefaults.defaultWireColour(redOnFeed, feed(60, 0), WireColour.BLACK)).isEqualTo(WireColour.BROWN);
    }

    @Test
    void theBusbarColourDoesNotChangeTheFeedColour() {
        PanelContent c = withRails(content(), rail(10, 150, List.of(dev(20, 0, 1, 2), dev(21, 1, 1, 2)),
                List.of(new app.electrical.core.model.Busbar(id(60), BusbarType.L3N, ItemColour.GREEN_YELLOW, id(20), 2))));
        assertThat(WireDefaults.defaultWireColour(c, feed(60, 3), WireColour.RED)).isEqualTo(WireColour.GREY);
    }
}
