package app.electrical.core.editor;

import static app.electrical.core.editor.EditorFixtures.world;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.Row;
import app.electrical.core.model.PanelContent;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Item lookups and mapping of a violation path to the item it belongs to. */
class ContentIndexTest {

    private final PanelContent world = world();
    private final ContentIndex index = ContentIndex.of(world);

    @Test
    void railsElementsBlocksAndBusbarsAreFoundWithTheirRail() {
        assertThat(index.rail(id(11))).get().extracting(ContentIndex.OnRail::railIndex).isEqualTo(1);
        assertThat(index.element(id(21))).get().extracting(e -> e.rail().id()).isEqualTo(id(10));
        assertThat(index.block(id(41))).get().extracting(b -> b.rail().orElseThrow().id()).isEqualTo(id(11));
        assertThat(index.block(id(41)).orElseThrow().row()).isEmpty();
        assertThat(index.rail(id(99))).isEmpty();
        assertThat(index.element(id(99))).isEmpty();
        assertThat(index.block(id(99))).isEmpty();
        assertThat(index.busbar(id(99))).isEmpty();
    }

    @Test
    void aRowBlockHasARowAndNoRail() {
        PanelContent c = EditorFixtures.withRows(world, List.of(EditorFixtures.rowBlock(50, 0, 2)), List.of());
        ContentIndex idx = ContentIndex.of(c);
        assertThat(idx.block(id(50)).orElseThrow().row()).contains(Row.TOP);
        assertThat(idx.block(id(50)).orElseThrow().rail()).isEmpty();
    }

    static Stream<Arguments> refs() {
        return Stream.of(
                Arguments.of(ItemRef.Kind.RAIL, 10, true), Arguments.of(ItemRef.Kind.ELEMENT, 20, true),
                Arguments.of(ItemRef.Kind.BLOCK, 40, true), Arguments.of(ItemRef.Kind.INPUT_CABLE, 1, true),
                Arguments.of(ItemRef.Kind.OUTPUT_CABLE, 4, true), Arguments.of(ItemRef.Kind.CABLE_WIRE, 2, true),
                Arguments.of(ItemRef.Kind.CABLE_WIRE, 5, true), Arguments.of(ItemRef.Kind.WIRE, 30, true),
                Arguments.of(ItemRef.Kind.RAIL, 99, false), Arguments.of(ItemRef.Kind.ELEMENT, 40, false),
                Arguments.of(ItemRef.Kind.BLOCK, 20, false), Arguments.of(ItemRef.Kind.BUSBAR, 60, false),
                Arguments.of(ItemRef.Kind.INPUT_CABLE, 4, false), Arguments.of(ItemRef.Kind.OUTPUT_CABLE, 1, false),
                Arguments.of(ItemRef.Kind.CABLE_WIRE, 1, false), Arguments.of(ItemRef.Kind.WIRE, 2, false));
    }

    @ParameterizedTest(name = "{0} {1} exists = {2}")
    @MethodSource("refs")
    void existsChecksTheKindOfTheReference(ItemRef.Kind kind, int n, boolean exists) {
        assertThat(index.exists(new ItemRef(kind, id(n)))).isEqualTo(exists);
    }

    private Optional<ItemRef> resolve(String path) {
        return ViolationItems.resolve(world, path);
    }

    @Test
    void aViolationPathMapsToTheItemItBelongsTo() {
        assertThat(resolve("content.rails[0].elements[1].label")).contains(new ItemRef(ItemRef.Kind.ELEMENT, id(21)));
        assertThat(resolve("content.rails[0].terminalBlocks[0].terminalCount")).contains(new ItemRef(ItemRef.Kind.BLOCK, id(40)));
        assertThat(resolve("content.rails[1].spacingMm")).contains(new ItemRef(ItemRef.Kind.RAIL, id(11)));
        assertThat(resolve("content.rails[0].elements[1]")).contains(new ItemRef(ItemRef.Kind.ELEMENT, id(21)));
        assertThat(resolve("content.inputCables[0].wires[1].colour")).contains(new ItemRef(ItemRef.Kind.CABLE_WIRE, id(3)));
        assertThat(resolve("content.inputCables[0].label")).contains(new ItemRef(ItemRef.Kind.INPUT_CABLE, id(1)));
        assertThat(resolve("content.outputCables[0].wires[0]")).contains(new ItemRef(ItemRef.Kind.CABLE_WIRE, id(5)));
        assertThat(resolve("content.outputCables[0].description")).contains(new ItemRef(ItemRef.Kind.OUTPUT_CABLE, id(4)));
        assertThat(resolve("content.wires[2].bends")).contains(new ItemRef(ItemRef.Kind.WIRE, id(32)));
    }

    @Test
    void aRowPathMapsToTheRowBlock() {
        PanelContent c = EditorFixtures.withRows(world, List.of(EditorFixtures.rowBlock(50, 0, 2)),
                List.of(EditorFixtures.rowBlock(51, 0, 2)));
        assertThat(ViolationItems.resolve(c, "content.terminalRow[0].offsetModules")).contains(new ItemRef(ItemRef.Kind.BLOCK, id(50)));
        assertThat(ViolationItems.resolve(c, "content.bottomTerminalRow[0]")).contains(new ItemRef(ItemRef.Kind.BLOCK, id(51)));
    }

    @Test
    void aBusbarPathMapsToTheBusbar() {
        PanelContent c = EditorFixtures.withRails(world, EditorFixtures.rail(10, 150, List.of(EditorFixtures.dev(20, 0, 1, 1),
                EditorFixtures.dev(21, 1, 1, 1)), List.of(EditorFixtures.busbar(60, app.electrical.core.model.BusbarType.L, 20, 2))));
        assertThat(ViolationItems.resolve(c, "content.rails[0].busbars[0].count")).contains(new ItemRef(ItemRef.Kind.BUSBAR, id(60)));
    }

    @Test
    void anItemIndexBeyondTheListFallsBackToTheRailOrNothing() {
        assertThat(resolve("content.rails[0].elements[9].label")).contains(new ItemRef(ItemRef.Kind.RAIL, id(10)));
        assertThat(resolve("content.rails[7].spacingMm")).isEmpty();
        assertThat(resolve("content.wires[9]")).isEmpty();
        assertThat(resolve("content.inputCables[5].label")).isEmpty();
        assertThat(resolve("content.outputCables[5].label")).isEmpty();
        assertThat(resolve("content.terminalRow[3]")).isEmpty();
    }

    @Test
    void aGeneralPathBelongsToNoItem() {
        assertThat(resolve("content.railWidthModules")).isEmpty();
        assertThat(resolve("content.inputCableSide")).isEmpty();
        assertThat(resolve("name")).isEmpty();
        assertThat(resolve("")).isEmpty();
        assertThat(resolve("content.unknown[0]")).isEmpty();
    }
}
