package app.electrical.core.summary;

import static app.electrical.core.support.Panels.base;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import app.electrical.core.model.AccessoryPhases;
import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.ContactSide;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Element;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.OutputLoad;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.model.WireColour;
import app.electrical.core.shortcircuit.ShortCircuit;
import app.electrical.core.shortcircuit.ShortCircuitChecker;
import app.electrical.core.support.Panels;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The on-screen content table, ported from the web {@code panelSummary.spec.ts} and {@code accessories.describe.spec.ts}. */
class PanelSummaryTest {

    private static final Translate T = UkTexts.UK;

    private static PanelSummary.Section section(List<PanelSummary.Section> sections, String id) {
        return sections.stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow();
    }

    private static app.electrical.core.model.Accessory named(app.electrical.core.model.Accessory a, String label,
                                                              String marking) {
        return new app.electrical.core.model.Accessory(a.id(), a.offsetModules(), a.widthModules(), label, marking,
                a.sidesSwapped(), a.type(), a.phases());
    }

    private static PanelContent world() {
        Rail rail = Panels.rail(10,
                List.of(Panels.labelled(Panels.breaker(20, 0, 2, 2), "Q1", "QF1"), Panels.breaker(21, 2, 2, 2)),
                List.of(Panels.block(40, 4, 1, 4)), List.of(Panels.busbar(60, BusbarType.LN, 20, 2)));
        PanelContent c = Panels.withRails(base(), rail);
        c = Panels.withCables(c, c.inputCables(), List.of(Panels.outputCable(901, 30, 2)));
        return Panels.withRows(c, List.of(Panels.block(50, 0, 2, 4)), List.of());
    }

    // ---- structure ----

    @Test
    void sectionsComeInTheDocumentedOrderWithHeadings() {
        List<PanelSummary.Section> sections = PanelSummary.build(world(), List.of(), T);

        assertThat(sections).extracting(PanelSummary.Section::id)
                .containsExactly("input", "output", "row-top", "row-bottom", "rails", "wires", "sc");
        assertThat(sections).allSatisfy(s -> assertThat(s.heading()).isNotBlank());
    }

    @Test
    void anItemPerCableRailAndWireWithCableWiresAsAHeadinglessGroup() {
        PanelContent c = Panels.withWires(world(), Panels.wire(70, Panels.source(1), Panels.in(20, 0)));
        List<PanelSummary.Section> sections = PanelSummary.build(c, List.of(), T);

        assertThat(section(sections, "input").items()).hasSize(1);
        assertThat(section(sections, "output").items()).hasSize(1);
        assertThat(section(sections, "rails").items()).hasSize(1);
        assertThat(section(sections, "wires").items()).hasSize(1);
        PanelSummary.Group group = section(sections, "input").items().get(0).groups().get(0);
        assertThat(group.heading()).isEmpty();
        assertThat(group.items()).hasSize(4);
        assertThat(group.items().get(0).text()).isEqualTo("Провід 1: коричневий");
    }

    @Test
    void aRailHasDevicesAndTerminalBlockGroupsAndABusbarGroupOnlyWithBusbars() {
        Rail plain = Panels.rail(10, Panels.breaker(20, 0, 2, 2));
        Rail withBar = Panels.rail(10, List.of(Panels.breaker(20, 0, 2, 2), Panels.breaker(21, 2, 2, 2)),
                List.of(Panels.busbar(60, BusbarType.L, 20, 2)));

        List<Optional<String>> plainGroups = PanelSummary.build(Panels.withRails(base(), plain), List.of(), T).stream()
                .filter(s -> s.id().equals("rails")).findFirst().orElseThrow().items().get(0).groups().stream()
                .map(PanelSummary.Group::heading).toList();
        List<Optional<String>> barGroups = PanelSummary.build(Panels.withRails(base(), withBar), List.of(), T).stream()
                .filter(s -> s.id().equals("rails")).findFirst().orElseThrow().items().get(0).groups().stream()
                .map(PanelSummary.Group::heading).toList();

        assertThat(plainGroups).containsExactly(Optional.of("Апарати"), Optional.of("Клемні блоки"));
        assertThat(barGroups).containsExactly(Optional.of("Апарати"), Optional.of("Шини"), Optional.of("Клемні блоки"));
    }

    @Test
    void emptyListsShowTheNoneTextAndThereIsNoAlertWithoutShortCircuits() {
        List<PanelSummary.Section> sections = PanelSummary.build(base(), List.of(), T);

        PanelSummary.Section output = section(sections, "output");
        assertThat(output.items()).isEmpty();
        assertThat(output.empty()).contains("немає");
        PanelSummary.Section sc = section(sections, "sc");
        assertThat(sc.alert()).isEmpty();
        assertThat(sc.empty()).contains("КЗ не виявлено");
        assertThat(section(sections, "rails").empty()).contains("немає");
        assertThat(section(sections, "row-top").empty()).contains("немає");
        assertThat(section(sections, "wires").empty()).isEmpty();
    }

    @Test
    void anEmptyPanelStillHasEverySectionAndNoWireItems() {
        List<PanelSummary.Section> sections = PanelSummary.build(base(), List.of(), T);

        assertThat(sections).hasSize(7);
        assertThat(section(sections, "wires").items()).isEmpty();
        assertThat(section(sections, "wires").notes()).containsExactly("Проводів: 0");
        assertThat(section(sections, "rails").notes()).containsExactly("Ширина рейок: 60 мод.");
    }

    @Test
    void theSameInputGivesEqualSections() {
        PanelContent c = world();

        assertThat(PanelSummary.build(c, List.of(), T)).isEqualTo(PanelSummary.build(c, List.of(), T));
    }

    // ---- short circuits ----

    @Test
    void eachShortCircuitIsListedAndTheAlertCarriesTheCount() {
        PanelContent c = Panels.withWires(base(), Panels.wire(30, Panels.source(1), Panels.source(2)));
        List<ShortCircuit> groups = ShortCircuitChecker.check(c);
        assertThat(groups).hasSize(1);

        PanelSummary.Section sc = section(PanelSummary.build(c, groups, T), "sc");

        assertThat(sc.items()).hasSize(1);
        assertThat(sc.alert()).contains("Виявлено КЗ: 1");
        assertThat(sc.items().get(0).text()).startsWith("Група 1: джерела — вхідний кабель 1, провід 1 (коричневий); ")
                .contains("провід №1");
    }

    @Test
    void aShortCircuitWithoutPanelWiresSaysThereAreNone() {
        PanelContent c = base();
        ShortCircuit group = new ShortCircuit(List.of(Panels.src(1), Panels.src(2)), List.of());

        PanelSummary.Section sc = section(PanelSummary.build(c, List.of(group), T), "sc");

        assertThat(sc.items().get(0).text()).endsWith("проводи — немає");
    }

    @Test
    void anUnknownIdInAShortCircuitGroupFallsBackToTheRawId() {
        ShortCircuit group = new ShortCircuit(List.of(id(777)), List.of(id(778)));

        PanelSummary.Section sc = section(PanelSummary.build(base(), List.of(group), T), "sc");

        assertThat(sc.items().get(0).text()).contains(id(777)).contains(id(778));
    }

    // ---- texts ----

    @Test
    void cableTitlesUseTheLabelWhenSetAndTheRatingFormatsDecimals() {
        InputCable cable = new InputCable(id(900), "ВРУ", 2305, 5050, 150,
                List.of(new CableWire(id(1), WireColour.BROWN)));
        OutputCable out = new OutputCable(id(901), "", "Освітлення", OutputLoad.LIGHTING,
                List.of(new CableWire(id(10), WireColour.BLUE)));
        PanelContent c = Panels.withCables(base(), List.of(cable), List.of(out));

        List<PanelSummary.Section> sections = PanelSummary.build(c, List.of(), UkTexts.UK);

        assertThat(section(sections, "input").items().get(0).text())
                .isEqualTo("Кабель 1 «ВРУ»: 230,5 В / 50,5 Гц / 1,5 мм²");
        assertThat(section(sections, "output").items().get(0).text()).isEqualTo("Кабель 1: Освітлення");
        assertThat(section(PanelSummary.build(c, List.of(), UkTexts.EN), "input").items().get(0).text())
                .isEqualTo("Кабель 1 «ВРУ»: 230.5 В / 50.5 Гц / 1.5 мм²");
    }

    @Test
    void theRatingDropsTrailingZeros() {
        PanelSummary.Section input = section(PanelSummary.build(base(), List.of(), T), "input");

        assertThat(input.items().get(0).text()).isEqualTo("Кабель 1: 230 В / 50 Гц / 4 мм²");
    }

    @Test
    void thePlacementNotesNameTheCableSides() {
        PanelContent c = new PanelContent(60, CableSide.LEFT, CableSide.RIGHT, base().inputCables(), List.of(),
                List.of(), List.of(), List.of(), List.of());

        List<PanelSummary.Section> sections = PanelSummary.build(c, List.of(), T);

        assertThat(section(sections, "input").notes()).containsExactly("Розташування: зліва");
        assertThat(section(sections, "output").notes()).containsExactly("Розташування: справа");
    }

    @Test
    void railItemsShowTheSpacingInMillimetresWithOneDecimalAtMost() {
        Rail whole = new Rail(id(5001), 1500, List.of(), List.of(), List.of());
        Rail decimal = new Rail(id(5002), 1503, List.of(), List.of(), List.of());

        List<PanelSummary.Item> items = section(PanelSummary.build(Panels.withRails(base(), whole, decimal), List.of(), T),
                "rails").items();

        assertThat(items.get(0).text()).isEqualTo("Рейка 1: відступ 150 мм");
        assertThat(items.get(1).text()).isEqualTo("Рейка 2: відступ 150,3 мм");
    }

    @Test
    void terminalBlocksAreDescribedInRowsAndOnRails() {
        TerminalBlock coloured = new TerminalBlock(id(51), 2, 1, 2, ItemColour.BLUE, "PE");
        Rail rail = Panels.rail(10, List.of(), List.of(Panels.block(40, 0, 1, 3),
                new TerminalBlock(id(41), 1, 1, 2, ItemColour.GREY, "N")), List.of());
        PanelContent c = Panels.withRows(Panels.withRails(base(), rail), List.of(Panels.block(50, 0, 2, 4)),
                List.of(coloured));

        List<PanelSummary.Section> sections = PanelSummary.build(c, List.of(), T);

        assertThat(section(sections, "row-top").items().get(0).text()).isEqualTo("Клемник: 2 мод., клем: 4, колір: сірий (типовий)");
        assertThat(section(sections, "row-bottom").items().get(0).text()).isEqualTo("PE: 1 мод., клем: 2, колір: синій");
        List<PanelSummary.Group> groups = section(sections, "rails").items().get(0).groups();
        assertThat(groups.get(1).items()).extracting(PanelSummary.Item::text)
                .containsExactly("1 мод., клем: 3, колір: сірий (типовий)", "N: 1 мод., клем: 2, колір: сірий");
    }

    @Test
    void devicesAtsAndAccessoriesAreDescribedWithTheirTypeFirst() {
        Describer d = new Describer(base(), T);

        assertThat(d.describeElement(Panels.labelled(Panels.device(20, 0, 2, DeviceStyle.RCBO, true, 2), "Q1", "QF1")))
                .isEqualTo("АВДТ Q1 (QF1), 2 мод., полюсів: 2, увімкнено");
        assertThat(d.describeElement(Panels.device(20, 0, 2, DeviceStyle.RCD, false, 2)))
                .isEqualTo("ПЗВ, 2 мод., полюсів: 2, вимкнено");
        assertThat(d.describeElement(Panels.device(20, 0, 2, DeviceStyle.SWITCH, true, 2)))
                .isEqualTo("Рубильник, 2 мод., полюсів: 2, увімкнено");
        assertThat(d.describeElement(Panels.device(20, 0, 2, true, false, true)))
                .isEqualTo("Автомат, 2 мод., полюсів: 2, увімкнено, транзитні полюси: 2");
        assertThat(d.describeElement(Panels.ats(20, 0, 2, AtsState.OFF, 1))).isEqualTo("АВР, 2 мод., стан: 0");
        assertThat(d.describeElement(Panels.ats(20, 0, 4, AtsState.B, 3))).isEqualTo("АВР, 4 мод., стан: Б, фаз: 3");
        assertThat(d.describeElement(named(Panels.accessory(20, 0, 2, AccessoryType.SPD, 1), "FV1", "")))
                .isEqualTo("ПЗІП FV1, 2 мод., фаз: 1");
        assertThat(d.describeElement(named(Panels.accessory(20, 0, 1, AccessoryType.LAMP, 3), "", "H1")))
                .isEqualTo("Сигнальна лампа (H1), 1 мод., фаз: 3");
        assertThat(d.describeElement(Panels.accessory(20, 0, 3, AccessoryType.SOCKET, 0))).isEqualTo("Розетка, 3 мод.");
    }

    @Test
    void aDeviceStyleNameDistinguishesRowsWithTheSameData() {
        Describer d = new Describer(base(), T);

        List<String> rows = List.of(DeviceStyle.RCD, DeviceStyle.RCBO, DeviceStyle.SWITCH).stream()
                .map(style -> d.describeElement(Panels.device(20, 0, 2, style, true, 2))).toList();

        assertThat(rows).doesNotHaveDuplicates();
    }

    @Test
    void busbarsShowTheirTypeNameAndColour() {
        Rail rail = new Rail(id(5001), 1500, List.<Element>of(Panels.breaker(20, 0, 1, 1), Panels.breaker(21, 1, 1, 1),
                Panels.breaker(22, 2, 1, 1)), List.of(), List.of(
                new app.electrical.core.model.Busbar(id(60), BusbarType.L3N, ItemColour.RED, id(20), 3)));

        PanelSummary.Item item = section(PanelSummary.build(Panels.withRails(base(), rail), List.of(), T), "rails")
                .items().get(0);

        assertThat(item.groups().get(1).items().get(0).text()).isEqualTo("Шина 3P+N: апаратів 3, колір: червоний");
        assertThat(Describer.busbarTypeName(BusbarType.L)).isEqualTo("L");
        assertThat(Describer.busbarTypeName(BusbarType.LN)).isEqualTo("L+N");
        assertThat(Describer.busbarTypeName(BusbarType.L3)).isEqualTo("3P");
    }

    // ---- endpoints ----

    private static Describer describerWithCoilAndLamp() {
        Rail rail = Panels.rail(10, List.<Element>of(
                Panels.labelled(Panels.device(20, 0, 1, DeviceStyle.CONTACTOR, true, 2), "KM1", ""),
                named(Panels.accessory(21, 2, 1, AccessoryType.LAMP, 3), "HL1", ""),
                Panels.ats(22, 4, 4, AtsState.A, 3)), List.of());
        return new Describer(Panels.withRails(base(), rail), T);
    }

    @Test
    void coilTerminalsAreNamedA1AndA2() {
        Describer d = describerWithCoilAndLamp();

        assertThat(d.describeEndpointOf(Panels.coil(20, 0))).isEqualTo("котушка KM1, A1");
        assertThat(d.describeEndpointOf(Panels.coil(20, 1))).isEqualTo("котушка KM1, A2");
    }

    @Test
    void aThreePhaseLampNamesItsRoles() {
        Describer d = describerWithCoilAndLamp();

        assertThat(List.of(0, 1, 2, 3).stream().map(role -> d.describeEndpointOf(Panels.in(21, role))).toList())
                .containsExactly("Сигнальна лампа HL1, вивід L1", "Сигнальна лампа HL1, вивід L2",
                        "Сигнальна лампа HL1, вивід L3", "Сигнальна лампа HL1, вивід N");
    }

    @Test
    void aThreePhaseAtsNamesSourcesAndLines() {
        Describer d = describerWithCoilAndLamp();

        assertThat(d.describeEndpointOf(Panels.in(22, 0))).isEqualTo("АВР №3, вхід А L1");
        assertThat(d.describeEndpointOf(Panels.in(22, 7))).isEqualTo("АВР №3, вхід Б L3");
        assertThat(d.describeEndpointOf(Panels.out(22, 0))).isEqualTo("АВР №3, вихід L1");
        assertThat(d.describeEndpointOf(Panels.out(22, 3))).isEqualTo("АВР №3, вихід L3");
    }

    @Test
    void anUnknownElementOrBlockOrBusbarDoesNotThrowAndShowsAQuestionMark() {
        Describer d = describerWithCoilAndLamp();

        assertThatCode(() -> d.describeEndpointOf(Panels.coil(99, 0))).doesNotThrowAnyException();
        assertThat(d.describeEndpointOf(Panels.in(99, 0))).isEqualTo("апарат ?, полюс 1 (вхід)");
        assertThat(d.describeEndpointOf(Panels.tb(99, 0, ContactSide.LEFT)))
                .isEqualTo("клемний блок №?, клема 1 (ліворуч)");
        assertThat(d.describeEndpointOf(Panels.feed(99, 1))).isEqualTo("шина ? №?, вивід N");
        assertThat(d.describeEndpointOf(Panels.cableWire(555))).isEqualTo(id(555));
    }

    @Test
    void aRowBlockEndpointNamesTheRowAndAnOutputCableWireIsDescribed() {
        PanelContent c = Panels.withRows(Panels.withCables(base(), base().inputCables(),
                List.of(Panels.outputCable(901, 30, 1))), List.of(Panels.block(50, 0, 1, 2)), List.of());
        Describer d = new Describer(c, T);

        assertThat(d.describeEndpointOf(Panels.tb(50, 1, ContactSide.BOTTOM)))
                .isEqualTo("клемник у верхньому ряду №1, клема 2 (знизу)");
        assertThat(d.describeEndpointOf(Panels.cableWire(30))).isEqualTo("вихідний кабель 1, провід 1 (синій)");
        assertThat(d.describeEndpointOf(Panels.source(2))).isEqualTo("вхідний кабель 1, провід 2 (коричневий)");
    }

    @Test
    void aPanelWireIsDescribedWithItsNumberColourAndCrossSection() {
        PanelContent c = Panels.withWires(Panels.withRails(base(), Panels.rail(10, Panels.breaker(20, 0, 1, 1))),
                Panels.wire(70, Panels.source(1), Panels.in(20, 0)));

        String text = new Describer(c, T).describeWire(0);

        assertThat(text).isEqualTo("№1 коричневий, 2,5 мм², вхідний кабель 1, провід 1 (коричневий) → апарат №1, полюс 1 (вхід)");
    }

    @Test
    void decimalFormatsFixedScaleIntegersWithoutTrailingZeros() {
        assertThat(Describer.decimal(2300, 1)).extracting(java.math.BigDecimal::toPlainString).isEqualTo("230");
        assertThat(Describer.decimal(5000, 2)).extracting(java.math.BigDecimal::toPlainString).isEqualTo("50");
        assertThat(Describer.decimal(150, 2)).extracting(java.math.BigDecimal::toPlainString).isEqualTo("1.5");
        assertThat(Describer.decimal(0, 1)).extracting(java.math.BigDecimal::toPlainString).isEqualTo("0");
    }

    @Test
    void accessoryRoleNamesFollowThePhases() {
        assertThat(Describer.accessoryRole(0, AccessoryPhases.ONE)).isEqualTo("L");
        assertThat(Describer.accessoryRole(0, AccessoryPhases.THREE)).isEqualTo("L1");
        assertThat(Describer.accessoryRole(4, AccessoryPhases.NONE)).isEqualTo("PE");
        assertThat(Describer.accessoryRole(9, AccessoryPhases.ONE)).isEqualTo("?");
        assertThat(Describer.accessoryRole(-1, AccessoryPhases.ONE)).isEqualTo("?");
    }
}
