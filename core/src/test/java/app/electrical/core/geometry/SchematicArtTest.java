package app.electrical.core.geometry;

import static app.electrical.core.support.Panels.base;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.Bend;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.ContactSide;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Element;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import app.electrical.core.support.Panels;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The drawing as data: layer order, wire paint, device state, themes. */
class SchematicArtTest {

    private static Drawing draw(PanelContent content, Set<String> shortCircuitWires, SchematicPalette palette) {
        return SchematicArt.of(content, FullPrintPanel.UK, shortCircuitWires, palette);
    }

    private static Drawing draw(PanelContent content) {
        return draw(content, Set.of(), SchematicPalette.LIGHT);
    }

    private static PanelContent withElements(Element... elements) {
        return Panels.withRails(base(), Panels.rail(1, elements));
    }

    private static List<Primitive> primitives(Drawing d, Part.Kind kind, String partId) {
        return d.parts().stream().filter(p -> p.kind() == kind && p.id().equals(partId))
                .flatMap(p -> p.primitives().stream()).toList();
    }

    private static List<Part.Kind> order(Drawing d) {
        List<Part.Kind> kinds = new ArrayList<>();
        for (Part part : d.parts()) {
            if (kinds.isEmpty() || kinds.get(kinds.size() - 1) != part.kind()) {
                kinds.add(part.kind());
            }
        }
        return kinds;
    }

    // ---- layers ----

    @Test
    void anEmptyPanelHasTheSheetAndBothTerminalRowBandsAndTheInputBox() {
        Drawing d = draw(base());

        assertThat(order(d)).containsExactly(Part.Kind.SHEET, Part.Kind.ROW_BAND, Part.Kind.CABLE_BOX,
                Part.Kind.CABLE_CONTACTS);
        assertThat(d.parts().stream().filter(p -> p.kind() == Part.Kind.ROW_BAND)).extracting(Part::id)
                .containsExactly("top", "bottom");
        assertThat(d.bounds()).isEqualTo(new Terminals.Bounds(0, 0, d.layout().width(), d.layout().height()));
    }

    @Test
    void wiresLieUnderTheBodiesAndContactsAndFeedsAboveThem() {
        PanelContent c = Panels.withRails(base(), Panels.rail(1, List.<Element>of(Panels.breaker(1, 0, 2, 2),
                Panels.breaker(2, 2, 2, 2)), List.of(Panels.block(40, 4, 1, 2)),
                List.of(Panels.busbar(60, BusbarType.LN, 1, 2))));
        c = Panels.withWires(c, Panels.wire(70, Panels.source(1), Panels.in(1, 0)));
        Drawing d = draw(c);

        List<Part.Kind> kinds = d.parts().stream().map(Part::kind).toList();
        int wire = kinds.indexOf(Part.Kind.WIRE);
        for (Part.Kind body : List.of(Part.Kind.CABLE_BOX, Part.Kind.RAIL_BLOCK, Part.Kind.ELEMENT, Part.Kind.BUSBAR)) {
            assertThat(kinds.indexOf(body)).as(body.name()).isGreaterThan(wire);
        }
        for (Part.Kind above : List.of(Part.Kind.CABLE_CONTACTS, Part.Kind.BLOCK_CONTACTS, Part.Kind.ELEMENT_CONTACTS,
                Part.Kind.BUSBAR_FEEDS)) {
            assertThat(kinds.indexOf(above)).as(above.name()).isGreaterThan(kinds.lastIndexOf(Part.Kind.BUSBAR));
        }
        assertThat(kinds.indexOf(Part.Kind.SHEET)).isZero();
        assertThat(kinds.indexOf(Part.Kind.RAIL)).isLessThan(wire);
    }

    @Test
    void everyPartCarriesTheIdOfItsModelItem() {
        PanelContent c = Panels.withRails(base(), Panels.rail(1, Panels.breaker(1, 0, 2, 2)));
        Drawing d = draw(Panels.withWires(c, Panels.wire(70, Panels.source(1), Panels.in(1, 0))));

        assertThat(primitives(d, Part.Kind.ELEMENT, id(1))).isNotEmpty();
        assertThat(primitives(d, Part.Kind.WIRE, id(70))).isNotEmpty();
        assertThat(primitives(d, Part.Kind.RAIL, id(5001))).isNotEmpty();
        assertThat(primitives(d, Part.Kind.CABLE_BOX, id(900))).isNotEmpty();
        assertThat(primitives(d, Part.Kind.ELEMENT_CONTACTS, id(1))).hasSize(4);
    }

    @Test
    void railsAreNumberedFromOne() {
        Drawing d = draw(Panels.withRails(base(), Panels.rail(1), Panels.rail(2)));

        List<String> numbers = d.parts().stream().filter(p -> p.kind() == Part.Kind.RAIL)
                .flatMap(p -> p.primitives().stream()).filter(Primitive.Label.class::isInstance)
                .map(p -> ((Primitive.Label) p).text()).toList();
        assertThat(numbers).containsExactly("1", "2");
    }

    @Test
    void theRowBandsCarryTheLocalisedRowTitles() {
        Drawing d = draw(base());

        assertThat(primitives(d, Part.Kind.ROW_BAND, "top")).filteredOn(Primitive.Label.class::isInstance)
                .extracting(p -> ((Primitive.Label) p).text()).containsExactly("Верхній ряд клемників");
        assertThat(primitives(d, Part.Kind.ROW_BAND, "bottom")).filteredOn(Primitive.Label.class::isInstance)
                .extracting(p -> ((Primitive.Label) p).text()).containsExactly("Нижній ряд клемників");
    }

    // ---- wires ----

    private static Wire coloured(int n, WireColour colour, CrossSection cs, List<Bend> bends) {
        return new Wire(id(n), colour, cs, Panels.source(1), Panels.in(1, 0), bends);
    }

    private static PanelContent withWire(Wire wire) {
        return Panels.withWires(Panels.withRails(base(), Panels.rail(1, Panels.breaker(1, 0, 2, 2))), wire);
    }

    @Test
    void aPlainWireIsOneRoundJoinedPathOfItsColourAndWidth() {
        Drawing d = draw(withWire(coloured(70, WireColour.RED, CrossSection.MM2_6, List.of())));

        List<Primitive> shapes = primitives(d, Part.Kind.WIRE, id(70));

        assertThat(shapes).hasSize(1);
        Style style = ((Primitive.Path) shapes.get(0)).style();
        assertThat(style.stroke()).isEqualTo("#d32f2f");
        assertThat(style.strokeWidth()).isEqualTo(22);
        assertThat(style.roundJoin()).isTrue();
        assertThat(style.hasFill()).isFalse();
    }

    @Test
    void aGreenYellowWireGetsADashedYellowOverlayOfTheSameWidthOnTop() {
        Drawing d = draw(withWire(coloured(70, WireColour.GREEN_YELLOW, CrossSection.MM2_4, List.of())));

        List<Primitive> shapes = primitives(d, Part.Kind.WIRE, id(70));

        assertThat(shapes).hasSize(2);
        Style base = ((Primitive.Path) shapes.get(0)).style();
        Style overlay = ((Primitive.Path) shapes.get(1)).style();
        assertThat(base.stroke()).isEqualTo("#2e9d3a");
        assertThat(overlay.stroke()).isEqualTo("#f2c200");
        assertThat(overlay.strokeWidth()).isEqualTo(base.strokeWidth()).isEqualTo(18);
        assertThat(overlay.dash()).containsExactly(30.0, 30.0);
    }

    @Test
    void aShortCircuitWireGetsAMagentaHaloTwoMillimetresWiderUnderTheWire() {
        Wire wire = coloured(70, WireColour.BROWN, CrossSection.MM2_2_5, List.of());
        Drawing d = draw(withWire(wire), Set.of(id(70)), SchematicPalette.LIGHT);

        List<Primitive> shapes = primitives(d, Part.Kind.WIRE, id(70));

        assertThat(shapes).hasSize(2);
        Style halo = ((Primitive.Path) shapes.get(0)).style();
        assertThat(halo.stroke()).isEqualTo("#ff00ff");
        assertThat(halo.strokeOpacity()).isEqualTo(0.5);
        assertThat(halo.strokeWidth()).isEqualTo(15 + 20);
        assertThat(((Primitive.Path) shapes.get(1)).style().stroke()).isEqualTo("#7b4a1e");
        assertThat(((Primitive.Path) shapes.get(0)).commands()).isEqualTo(((Primitive.Path) shapes.get(1)).commands());
    }

    @Test
    void aHaloIdThatMatchesNoWireIsIgnored() {
        Drawing d = draw(withWire(coloured(70, WireColour.BROWN, CrossSection.MM2_2_5, List.of())),
                Set.of(id(999)), SchematicPalette.LIGHT);

        assertThat(primitives(d, Part.Kind.WIRE, id(70))).hasSize(1);
    }

    @Test
    void aWireWithAnUnknownEndpointIsNotDrawn() {
        Wire dangling = new Wire(id(70), WireColour.BROWN, CrossSection.MM2_2_5, Panels.source(1), Panels.in(99, 0),
                List.of());
        Drawing d = draw(withWire(dangling));

        assertThat(d.parts()).noneMatch(p -> p.kind() == Part.Kind.WIRE);
        assertThat(SchematicArt.wirePart(d.layout(), dangling, false)).isEmpty();
    }

    @Test
    void theWirePaintDoesNotChangeWithTheTheme() {
        Wire wire = coloured(70, WireColour.BLUE, CrossSection.MM2_2_5, List.of());
        Drawing light = draw(withWire(wire), Set.of(id(70)), SchematicPalette.LIGHT);
        Drawing dark = draw(withWire(wire), Set.of(id(70)), SchematicPalette.DARK);

        assertThat(primitives(dark, Part.Kind.WIRE, id(70))).isEqualTo(primitives(light, Part.Kind.WIRE, id(70)));
        assertThat(((Primitive.Rect) dark.parts().get(0).primitives().get(0)).style().fill()).isEqualTo("#20252c");
        assertThat(((Primitive.Rect) light.parts().get(0).primitives().get(0)).style().fill()).isEqualTo("#ffffff");
    }

    @Test
    void aBendOutsideTheSheetExtendsTheViewBoundsButNotTheLayout() {
        Drawing d = draw(withWire(coloured(70, WireColour.BROWN, CrossSection.MM2_2_5, List.of(new Bend(-300, 12000)))));

        assertThat(d.bounds().x()).isEqualTo(-300);
        assertThat(d.bounds().y()).isEqualTo(0);
        assertThat(d.bounds().y() + d.bounds().h()).isEqualTo(12000);
        assertThat(d.layout().width()).isLessThan(d.bounds().w());
    }

    // ---- device state ----

    private static Style leverStyle(Drawing d, String elementId) {
        return primitives(d, Part.Kind.ELEMENT, elementId).stream().filter(Primitive.Rect.class::isInstance)
                .map(p -> ((Primitive.Rect) p).style())
                .filter(s -> s.fill().equals(Styles.LEVER_ON) || s.fill().equals(Styles.LEVER_OFF)).findFirst()
                .orElseThrow();
    }

    @Test
    void theLeverShowsTheOnOffStateOfADevice() {
        Drawing on = draw(withElements(Panels.device(1, 0, 1, DeviceStyle.BREAKER, true, 1)));
        Drawing off = draw(withElements(Panels.device(1, 0, 1, DeviceStyle.BREAKER, false, 1)));

        assertThat(leverStyle(on, id(1)).fill()).isEqualTo("#c62828");
        assertThat(leverStyle(off, id(1)).fill()).isEqualTo("#2b2f36");
        assertThat(primitives(on, Part.Kind.ELEMENT, id(1)).stream().filter(Primitive.Label.class::isInstance)
                .map(p -> ((Primitive.Label) p).text())).contains("I").doesNotContain("T");
        assertThat(primitives(off, Part.Kind.ELEMENT, id(1)).stream().filter(Primitive.Label.class::isInstance)
                .map(p -> ((Primitive.Label) p).text())).contains("O");
    }

    @Test
    void theBodyOfAnOffDeviceUsesTheAlternateFill() {
        Drawing on = draw(withElements(Panels.device(1, 0, 1, DeviceStyle.BREAKER, true, 1)));
        Drawing off = draw(withElements(Panels.device(1, 0, 1, DeviceStyle.BREAKER, false, 1)));

        Primitive.Rect bodyOn = (Primitive.Rect) primitives(on, Part.Kind.ELEMENT, id(1)).get(0);
        Primitive.Rect bodyOff = (Primitive.Rect) primitives(off, Part.Kind.ELEMENT, id(1)).get(0);
        assertThat(bodyOn.style().fill()).isEqualTo("#fafbfc");
        assertThat(bodyOff.style().fill()).isEqualTo("#e8ebef");
    }

    @Test
    void aTransitPoleHasAMarkAtItsTerminalsAndOthersDoNot() {
        Drawing plain = draw(withElements(Panels.device(1, 0, 2, true, false, false)));
        Drawing transit = draw(withElements(Panels.device(1, 0, 2, true, false, true)));

        assertThat(primitives(plain, Part.Kind.ELEMENT, id(1))).noneMatch(Primitive.Polygon.class::isInstance);
        assertThat(primitives(transit, Part.Kind.ELEMENT, id(1)).stream().filter(Primitive.Polygon.class::isInstance))
                .hasSize(2);
    }

    @Test
    void everyDeviceStyleIsDrawnWithItsOwnControls() {
        for (DeviceStyle style : DeviceStyle.values()) {
            Drawing d = draw(withElements(Panels.device(1, 0, 2, style, true, style.hasCoil() ? 1 : 2)));

            assertThat(primitives(d, Part.Kind.ELEMENT, id(1)).size()).as(style.name()).isGreaterThan(8);
        }
        assertThat(primitives(draw(withElements(Panels.device(1, 0, 2, DeviceStyle.RCD, true, 2))), Part.Kind.ELEMENT, id(1))
                .stream().filter(Primitive.Label.class::isInstance).map(p -> ((Primitive.Label) p).text()))
                .contains("T");
        assertThat(primitives(draw(withElements(Panels.device(1, 0, 2, DeviceStyle.RCBO, true, 2))), Part.Kind.ELEMENT, id(1))
                .stream().filter(Primitive.Label.class::isInstance).map(p -> ((Primitive.Label) p).text()))
                .contains("T", "Δ");
        assertThat(primitives(draw(withElements(Panels.device(1, 0, 2, DeviceStyle.VOLTAGE_RELAY, false, 2))),
                Part.Kind.ELEMENT, id(1)).stream().filter(Primitive.Label.class::isInstance)
                .map(p -> ((Primitive.Label) p).text())).contains("---");
    }

    @Test
    void aCoilDeviceHasCoilTerminalsA1AtTheInputEdgeAndSwappedItIsExchanged() {
        Drawing d = draw(withElements(Panels.device(1, 0, 1, DeviceStyle.CONTACTOR, true, 2)));
        Drawing swapped = draw(withElements(Panels.swapped(Panels.device(1, 0, 1, DeviceStyle.CONTACTOR, true, 2))));

        List<Primitive.Label> labels = primitives(d, Part.Kind.ELEMENT, id(1)).stream()
                .filter(Primitive.Label.class::isInstance).map(Primitive.Label.class::cast).toList();
        Primitive.Label a1 = labels.stream().filter(l -> l.text().equals("A1")).findFirst().orElseThrow();
        Primitive.Label a2 = labels.stream().filter(l -> l.text().equals("A2")).findFirst().orElseThrow();
        assertThat(a1.y()).isLessThan(a2.y());
        Primitive.Label swappedA1 = primitives(swapped, Part.Kind.ELEMENT, id(1)).stream()
                .filter(Primitive.Label.class::isInstance).map(Primitive.Label.class::cast)
                .filter(l -> l.text().equals("A1")).findFirst().orElseThrow();
        assertThat(swappedA1.y()).isEqualTo(a2.y());
        assertThat(primitives(d, Part.Kind.ELEMENT_CONTACTS, id(1))).hasSize(6);
    }

    @Test
    void theAtsPointerLeansTowardsTheActiveSource() {
        double[] dx = new double[3];
        AtsState[] states = {AtsState.A, AtsState.OFF, AtsState.B};
        for (int i = 0; i < 3; i++) {
            Drawing d = draw(withElements(Panels.ats(1, 0, 3, states[i], 1)));
            Primitive.Line pointer = primitives(d, Part.Kind.ELEMENT, id(1)).stream()
                    .filter(Primitive.Line.class::isInstance).map(Primitive.Line.class::cast)
                    .filter(l -> l.style().equals(Styles.ATS_POINTER)).findFirst().orElseThrow();
            dx[i] = pointer.x2() - pointer.x1();
        }
        assertThat(dx[0]).isNegative();
        assertThat(dx[1]).isZero();
        assertThat(dx[2]).isPositive();
        assertThat(dx[0]).isEqualTo(-dx[2]);
    }

    @Test
    void theAtsLedOfTheActiveSourceIsGreen() {
        for (AtsState state : AtsState.values()) {
            Drawing d = draw(withElements(Panels.ats(1, 0, 3, state, 1)));
            List<Primitive.Circle> leds = primitives(d, Part.Kind.ELEMENT, id(1)).stream()
                    .filter(Primitive.Circle.class::isInstance).map(Primitive.Circle.class::cast)
                    .filter(c -> c.r() == 14 && c.style().strokeWidth() == 3).toList();

            assertThat(leds).hasSize(2);
            assertThat(leds.get(0).style().fill().equals(Colours.GREEN)).isEqualTo(state == AtsState.A);
            assertThat(leds.get(1).style().fill().equals(Colours.GREEN)).isEqualTo(state == AtsState.B);
        }
    }

    @Test
    void aThreePhaseAtsLabelsItsLinesAndAOnePhaseOneDoesNot() {
        List<String> three = primitives(draw(withElements(Panels.ats(1, 0, 4, AtsState.A, 3))), Part.Kind.ELEMENT, id(1))
                .stream().filter(Primitive.Label.class::isInstance).map(p -> ((Primitive.Label) p).text()).toList();
        List<String> one = primitives(draw(withElements(Panels.ats(1, 0, 2, AtsState.A, 1))), Part.Kind.ELEMENT, id(1))
                .stream().filter(Primitive.Label.class::isInstance).map(p -> ((Primitive.Label) p).text()).toList();

        assertThat(three).contains("L1", "L2", "L3", "N", "АВР");
        assertThat(one).doesNotContain("L1", "L2", "L3").contains("АВР");
    }

    @Test
    void accessoriesGetOneContactDotPerTerminal() {
        Drawing d = draw(withElements(Panels.accessory(1, 0, 2, AccessoryType.SPD, 1),
                Panels.accessory(2, 2, 3, AccessoryType.SOCKET, 0), Panels.accessory(3, 5, 1, AccessoryType.LAMP, 3)));

        assertThat(primitives(d, Part.Kind.ELEMENT_CONTACTS, id(1))).hasSize(3);
        assertThat(primitives(d, Part.Kind.ELEMENT_CONTACTS, id(2))).hasSize(3);
        assertThat(primitives(d, Part.Kind.ELEMENT_CONTACTS, id(3))).hasSize(4);
    }

    @Test
    void cableBoxesShowTheCaptionTheLabelAndTheIconOfTheirKind() {
        PanelContent c = Panels.withCables(base(), base().inputCables(), List.of(Panels.outputCable(901, 30, 2)));
        Drawing d = draw(c);

        List<Primitive> input = primitives(d, Part.Kind.CABLE_BOX, id(900));
        List<Primitive> output = primitives(d, Part.Kind.CABLE_BOX, id(901));
        assertThat(input).filteredOn(Primitive.Label.class::isInstance).extracting(p -> ((Primitive.Label) p).text())
                .containsExactly("Вх 1");
        assertThat(output).filteredOn(Primitive.Label.class::isInstance).extracting(p -> ((Primitive.Label) p).text())
                .containsExactly("Вих 1");
        assertThat(input).filteredOn(Primitive.Icon.class::isInstance).extracting(p -> ((Primitive.Icon) p).path())
                .containsExactly(CableIcon.FLASH.path());
        assertThat(output).filteredOn(Primitive.Icon.class::isInstance).extracting(p -> ((Primitive.Icon) p).path())
                .containsExactly(CableIcon.SOCKET.path());
    }

    @Test
    void everyCableWirePointGetsADotRingedBySheetColourOrYellowForGreenYellow() {
        Drawing d = draw(base());

        List<Primitive> dots = primitives(d, Part.Kind.CABLE_CONTACTS, id(900));

        assertThat(dots).hasSize(4);
        assertThat(dots).allSatisfy(p -> {
            Primitive.Circle circle = (Primitive.Circle) p;
            assertThat(circle.r()).isEqualTo(CableBoxContent.DOT_R - CableBoxContent.DOT_STROKE / 2.0);
            assertThat(circle.style().stroke()).isEqualTo("#ffffff");
            assertThat(circle.style().fill()).isEqualTo("#7b4a1e");
        });
    }

    @Test
    void theDrawingOfTheSamePanelIsDeterministic() {
        PanelContent c = FullPrintPanel.content();

        Drawing first = draw(c);
        Drawing second = draw(c);

        assertThat(second.layout()).isEqualTo(first.layout());
        assertThat(second.bounds()).isEqualTo(first.bounds());
        assertThat(second.parts()).hasSameSizeAs(first.parts());
        for (int i = 0; i < first.parts().size(); i++) {
            Part a = first.parts().get(i);
            Part b = second.parts().get(i);
            assertThat(b.kind()).isEqualTo(a.kind());
            assertThat(b.id()).isEqualTo(a.id());
            assertThat(b.primitives()).hasSameSizeAs(a.primitives());
            for (int j = 0; j < a.primitives().size(); j++) {
                if (a.primitives().get(j) instanceof Primitive.Polygon p) {
                    Primitive.Polygon q = (Primitive.Polygon) b.primitives().get(j);
                    assertThat(java.util.Arrays.deepEquals(q.points().toArray(), p.points().toArray())).isTrue();
                    assertThat(q.style()).isEqualTo(p.style());
                } else {
                    assertThat(b.primitives().get(j)).isEqualTo(a.primitives().get(j));
                }
            }
        }
    }

    @Test
    void aBusbarIsDrawnAboveItsDevicesWithOneFeedDotPerFeed() {
        PanelContent c = Panels.withRails(base(), Panels.rail(1, List.<Element>of(Panels.breaker(1, 0, 2, 2),
                Panels.breaker(2, 2, 2, 2)), List.of(Panels.busbar(60, BusbarType.L3N, 1, 2))));
        Drawing d = draw(c);

        assertThat(primitives(d, Part.Kind.BUSBAR, id(60))).isNotEmpty();
        assertThat(primitives(d, Part.Kind.BUSBAR_FEEDS, id(60)).stream().filter(Primitive.Circle.class::isInstance))
                .hasSize(4);
    }

    // ---- wire casing (energisation) and green-yellow stripes ----

    private static PanelContent oneWire() {
        return Panels.withWires(base(), Panels.wire(70, Panels.source(1), Panels.source(2)));
    }

    private static List<Primitive> wirePrimitives(Drawing d) {
        return primitives(d, Part.Kind.WIRE, id(70));
    }

    @Test
    void anEnergisedWireHasTheCasingFirstAtFullOpacityAndSixWider() {
        for (SchematicPalette palette : List.of(SchematicPalette.LIGHT, SchematicPalette.DARK)) {
            Drawing d = SchematicArt.of(oneWire(), FullPrintPanel.UK, Set.of(), Set.of(id(70)), palette);

            List<Primitive> prims = wirePrimitives(d);
            assertThat(prims).hasSize(2);
            Style casing = ((Primitive.Path) prims.get(0)).style();
            Style wire = ((Primitive.Path) prims.get(1)).style();
            assertThat(casing.stroke()).isEqualTo(palette.casing());
            assertThat(casing.strokeOpacity()).isEqualTo(1);
            assertThat(casing.strokeWidth()).isEqualTo(wire.strokeWidth() + 6).isEqualTo(Styles.wireWidth(
                    CrossSection.MM2_2_5) + SchematicArt.CASING_EXTRA);
        }
    }

    @Test
    void theLayersOfAWireAreHaloThenCasingThenTheWire() {
        Drawing d = SchematicArt.of(oneWire(), FullPrintPanel.UK, Set.of(id(70)), Set.of(id(70)), SchematicPalette.LIGHT);

        List<Primitive> prims = wirePrimitives(d);
        assertThat(prims).hasSize(3);
        assertThat(((Primitive.Path) prims.get(0)).style().stroke()).isEqualTo(Colours.SHORT_CIRCUIT_HALO);
        assertThat(((Primitive.Path) prims.get(1)).style().stroke()).isEqualTo("#3b4658");
        assertThat(((Primitive.Path) prims.get(2)).style().stroke()).isEqualTo(Colours.BROWN);
    }

    @Test
    void aWireThatIsNotEnergisedHasNoCasing() {
        Drawing d = SchematicArt.of(oneWire(), FullPrintPanel.UK, Set.of(), Set.of(id(71)), SchematicPalette.LIGHT);

        assertThat(wirePrimitives(d)).hasSize(1);
        assertThat(((Primitive.Path) wirePrimitives(d).get(0)).style().stroke()).isEqualTo(Colours.BROWN);
    }

    @Test
    void theOldOverloadDrawsNoCasing() {
        assertThat(wirePrimitives(draw(oneWire()))).hasSize(1);
        assertThat(wirePrimitives(draw(oneWire(), Set.of(id(70)), SchematicPalette.LIGHT))).hasSize(2);
    }

    @Test
    void stripesAreAThinDashedFrameInsideTheBlockBody() {
        Primitive.Rect r = (Primitive.Rect) Styles.stripes(100, 200, 175, 900, Styles.STRIPES_INSET);

        assertThat(r.x()).isEqualTo(109);
        assertThat(r.y()).isEqualTo(209);
        assertThat(r.w()).isEqualTo(157);
        assertThat(r.h()).isEqualTo(882);
        assertThat(r.rx()).isEqualTo(2);
        assertThat(r.style()).isSameAs(Styles.STRIPES);
    }

    @Test
    void busbarStripesUseTheSmallerInset() {
        Primitive.Rect r = (Primitive.Rect) Styles.stripes(0, 0, 400, 60, Styles.STRIPES_INSET_BUSBAR);

        assertThat(r.x()).isEqualTo(8);
        assertThat(r.y()).isEqualTo(8);
        assertThat(r.w()).isEqualTo(384);
        assertThat(r.h()).isEqualTo(44);
    }

    @Test
    void stripesOfATinyBodyClampToZeroSize() {
        Primitive.Rect r = (Primitive.Rect) Styles.stripes(0, 0, 10, 4, Styles.STRIPES_INSET);

        assertThat(r.w()).isZero();
        assertThat(r.h()).isZero();
    }

    @Test
    void aGreenYellowBlockAndBusbarDrawTheInsetFrame() {
        TerminalBlock gy = new TerminalBlock(id(40), 4, 1, 2,
                ItemColour.GREEN_YELLOW, "");
        PanelContent c = Panels.withRails(base(), Panels.rail(1, List.<Element>of(Panels.breaker(1, 0, 2, 2),
                Panels.breaker(2, 2, 2, 2)), List.of(gy), List.of(new Busbar(id(60),
                BusbarType.LN, ItemColour.GREEN_YELLOW, id(1), 2))));
        Drawing d = draw(c);

        for (String partId : List.of(id(40), id(60))) {
            List<Primitive> prims = d.parts().stream().filter(p -> p.id().equals(partId)
                    && (p.kind() == Part.Kind.RAIL_BLOCK || p.kind() == Part.Kind.BUSBAR))
                    .flatMap(p -> p.primitives().stream()).toList();
            Primitive.Rect body = (Primitive.Rect) prims.get(0);
            Primitive.Rect frame = prims.stream().filter(p -> p instanceof Primitive.Rect r && r.style() == Styles.STRIPES)
                    .map(Primitive.Rect.class::cast).findFirst().orElseThrow();
            double inset = partId.equals(id(40)) ? Styles.STRIPES_INSET : Styles.STRIPES_INSET_BUSBAR;
            assertThat(frame.x()).isEqualTo(body.x() + inset);
            assertThat(frame.w()).isEqualTo(body.w() - 2 * inset);
        }
    }
}
