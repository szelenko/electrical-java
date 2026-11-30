package app.electrical.core.pdf;

import static app.electrical.core.support.Panels.base;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.BusbarType;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.OutputLoad;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.WireColour;
import app.electrical.core.shortcircuit.ShortCircuit;
import app.electrical.core.summary.UkTexts;
import app.electrical.core.support.Panels;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** The flat table sent to the PDF (web {@code buildPdfTable}, {@code pdfExport.spec.ts}). */
class ContentTableTest {

    private static ContentTable.Table build(PanelContent content, List<ShortCircuit> groups) {
        return ContentTable.build(content, groups, UkTexts.UK, "Таблиця вмісту");
    }

    private static ContentTable.Section section(ContentTable.Table table, String heading) {
        return table.sections().stream().filter(s -> s.heading().equals(heading)).findFirst().orElseThrow();
    }

    @Test
    void theTableKeepsItsTitleAndOneSectionPerSummarySectionInOrder() {
        ContentTable.Table table = build(base(), List.of());

        assertThat(table.title()).isEqualTo("Таблиця вмісту");
        assertThat(table.sections()).extracting(ContentTable.Section::heading).containsExactly("Вхідні кабелі",
                "Вихідні кабелі", "Верхній ряд клемників", "Нижній ряд клемників", "DIN-рейки", "Проводи щита",
                "Короткі замикання");
    }

    @Test
    void anEmptyPanelHasNotesAndEmptyTextsInsteadOfItems() {
        ContentTable.Table table = build(base(), List.of());

        assertThat(section(table, "Вихідні кабелі").rows()).containsExactly(List.of("Розташування: знизу"), List.of("немає"));
        assertThat(section(table, "Верхній ряд клемників").rows()).containsExactly(List.of("немає"));
        assertThat(section(table, "Проводи щита").rows()).containsExactly(List.of("Проводів: 0"));
        assertThat(section(table, "Короткі замикання").rows()).containsExactly(List.of("КЗ не виявлено"));
    }

    @Test
    void aCableIsOneRowOfItsTextAndItsWires() {
        ContentTable.Table table = build(base(), List.of());

        assertThat(section(table, "Вхідні кабелі").rows()).containsExactly(
                List.of("Розташування: зверху"),
                List.of("Кабель 1: 230 В / 50 Гц / 4 мм²", "Провід 1: коричневий", "Провід 2: коричневий",
                        "Провід 3: коричневий", "Провід 4: коричневий"));
    }

    @Test
    void anItemWithMoreThanTenCellsSplitsIntoRowsOfAtMostTen() {
        InputCable wide = new InputCable(id(900), "", 2300, 5000, 400, IntStream.rangeClosed(1, 12)
                .mapToObj(i -> new CableWire(id(i), WireColour.BROWN)).toList());
        ContentTable.Table table = build(Panels.withCables(base(), List.of(wide), List.of()), List.of());

        List<List<String>> rows = section(table, "Вхідні кабелі").rows();

        // the note row, then 13 cells -> 10 + 3
        assertThat(rows).hasSize(3);
        assertThat(rows.get(1)).hasSize(10);
        assertThat(rows.get(2)).hasSize(3);
        assertThat(rows.get(2).get(2)).isEqualTo("Провід 12: коричневий");
    }

    @Test
    void aHeadedSubListBecomesAHeadingRowAndDashedRowsAndAnEmptyListSaysNone() {
        Rail rail = Panels.rail(10, List.of(Panels.breaker(20, 0, 2, 2), Panels.breaker(21, 2, 2, 2)),
                List.of(Panels.busbar(60, BusbarType.L, 20, 2)));
        ContentTable.Table table = build(Panels.withRails(base(), rail), List.of());

        assertThat(section(table, "DIN-рейки").rows()).containsExactly(
                List.of("Ширина рейок: 60 мод."),
                List.of("Рейка 1: відступ 150 мм"),
                List.of("Апарати"),
                List.of("– Автомат, 2 мод., полюсів: 2, увімкнено"),
                List.of("– Автомат, 2 мод., полюсів: 2, увімкнено"),
                List.of("Шини"),
                List.of("– Шина L: апаратів 2, колір: сірий (типовий)"),
                List.of("Клемні блоки"),
                List.of("– немає"));
    }

    @Test
    void aRailWithoutDevicesSaysNoneUnderTheDevicesHeading() {
        // a busbar group exists only with busbars, so every rail group here has an empty text; the heading-only
        // case is a busbar-free rail with no devices: the devices group says none
        Rail rail = Panels.rail(10);
        ContentTable.Table table = build(Panels.withRails(base(), rail), List.of());

        assertThat(section(table, "DIN-рейки").rows()).contains(List.of("Апарати"), List.of("– немає"));
    }

    @Test
    void shortCircuitsAreListedAfterTheAlert() {
        PanelContent c = Panels.withWires(base(), Panels.wire(30, Panels.source(1), Panels.source(2)));
        ShortCircuit group = new ShortCircuit(List.of(Panels.src(1), Panels.src(2)), List.of(id(30)));

        List<List<String>> rows = section(build(c, List.of(group)), "Короткі замикання").rows();

        assertThat(rows.get(0)).containsExactly("Виявлено КЗ: 1");
        assertThat(rows.get(1)).hasSize(1);
        assertThat(rows.get(1).get(0)).startsWith("Група 1: джерела — ").endsWith("проводи — провід №1");
    }

    @Test
    void aCellOfExactlyFiveHundredCharactersIsKept() {
        String text = "x".repeat(ContentTable.MAX_CELL_CHARS);

        assertThat(ContentTable.clip(text)).isEqualTo(text);
        assertThat(ContentTable.clip("short")).isEqualTo("short");
    }

    @Test
    void aLongerCellIsCutToFiveHundredCharactersEndingWithAnEllipsis() {
        String clipped = ContentTable.clip("x".repeat(501));

        assertThat(clipped).hasSize(500).endsWith("…");
        assertThat(clipped.substring(0, 499)).isEqualTo("x".repeat(499));
    }

    @Test
    void cuttingCountsCodePointsNotUtf16Units() {
        String text = "😀".repeat(501);

        String clipped = ContentTable.clip(text);

        assertThat(clipped.codePointCount(0, clipped.length())).isEqualTo(500);
        assertThat(clipped).endsWith("😀…");
        assertThat(ContentTable.clip("😀".repeat(500))).isEqualTo("😀".repeat(500));
    }

    @Test
    void aLongDescriptionInTheTableIsClipped() {
        OutputCable cable = new OutputCable(id(901), "", "д".repeat(600), OutputLoad.SOCKET,
                List.of(new CableWire(id(30), WireColour.BLUE)));
        ContentTable.Table table = build(Panels.withCables(base(), base().inputCables(), List.of(cable)), List.of());

        List<List<String>> rows = section(table, "Вихідні кабелі").rows();

        assertThat(rows).allSatisfy(row -> assertThat(row).hasSizeLessThanOrEqualTo(ContentTable.MAX_CELLS_PER_ROW)
                .allSatisfy(cell -> assertThat(cell.codePointCount(0, cell.length())).isLessThanOrEqualTo(500)));
        assertThat(rows.get(1).get(0)).endsWith("…");
    }

    @Test
    void theTableIsImmutable() {
        ContentTable.Table table = build(base(), List.of());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> table.sections().add(null))
                .isInstanceOf(UnsupportedOperationException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> table.sections().get(0).rows().get(0).add("x"))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
