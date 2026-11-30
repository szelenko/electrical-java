package app.electrical.app.export;

import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.editor.DrawingCaptions;
import app.electrical.app.i18n.Messages;
import app.electrical.app.testing.Sample;
import app.electrical.core.geometry.Drawing;
import app.electrical.core.geometry.SchematicArt;
import app.electrical.core.geometry.SchematicPalette;
import app.electrical.core.pdf.ContentTable;
import app.electrical.core.pdf.Orientation;
import app.electrical.core.pdf.PageGeometry;
import app.electrical.core.pdf.Paper;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A section heading and its first row when that row is a single huge one (taller than the space left under the
 * heading, shorter than a page): they are never separated, wherever the heading falls on the page.
 */
class PdfTableHeadingTest {

    private static final String HEADING = "ВЕЛИКИЙ-РОЗДІЛ";
    private static final String FIRST_WORD = "ПЕРШИЙ";
    private static final String LAST_WORD = "ОСТАННІЙ";
    private static final String FILLER_HEADING = "ЗАПОВНЮВАЧ";
    private static final Object[][] SHEETS = {{Paper.A4, Orientation.PORTRAIT}, {Paper.A3, Orientation.LANDSCAPE}};
    /** Filler words that make the huge row roughly half a page and most of a page on the sheets above. */
    private static final int[] WORD_COUNTS = {110, 240};

    @TempDir
    Path dir;

    private final Messages messages = new Messages();

    private static String hugeRow(int words) {
        StringBuilder text = new StringBuilder(FIRST_WORD);
        for (int i = 0; i < words; i++) {
            text.append(" слово");
        }
        return text.append(' ').append(LAST_WORD).toString();
    }

    private static ContentTable.Table table(int fillerRows, int words) {
        List<ContentTable.Section> sections = new ArrayList<>();
        if (fillerRows > 0) {
            List<List<String>> rows = new ArrayList<>();
            for (int i = 0; i < fillerRows; i++) {
                rows.add(List.of(String.format("ФІЛЕР-%03d", i)));
            }
            sections.add(new ContentTable.Section(FILLER_HEADING, rows));
        }
        sections.add(new ContentTable.Section(HEADING, List.of(List.of(hugeRow(words)))));
        return new ContentTable.Table("Таблиця", sections);
    }

    private List<String> pageTexts(ContentTable.Table table, Paper paper, Orientation orientation, String file) throws IOException {
        Drawing drawing = SchematicArt.of(Sample.content(), DrawingCaptions.of(messages.texts()), Set.of(),
                SchematicPalette.LIGHT);
        Path target = dir.resolve(file);
        PdfDocument.write(target, drawing, table, PageGeometry.of(paper, orientation),
                new PdfDocument.Stamp("P", "28.11.2026 23:54", 0, "Сторінка", "з", "Коротких замикань"));
        List<String> texts = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(target.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            for (int page = 1; page <= document.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                texts.add(stripper.getText(document));
            }
        }
        return texts;
    }

    private static int pageOf(List<String> pages, String marker) {
        for (int i = 0; i < pages.size(); i++) {
            if (pages.get(i).contains(marker)) {
                return i + 1;
            }
        }
        return -1;
    }

    private static int lastPageOf(List<String> pages, String marker) {
        for (int i = pages.size() - 1; i >= 0; i--) {
            if (pages.get(i).contains(marker)) {
                return i + 1;
            }
        }
        return -1;
    }

    private static long count(List<String> pages, String word) {
        return pages.stream().mapToLong(p -> p.split(word, -1).length - 1L).sum();
    }

    @Test
    void aSingleHugeFirstRowStaysWithItsHeadingWhereverTheHeadingFalls() throws IOException {
        for (Object[] sheet : SHEETS) {
            Paper paper = (Paper) sheet[0];
            Orientation orientation = (Orientation) sheet[1];
            for (int words : WORD_COUNTS) {
                // the row is shorter than a page: alone at the top of the table pages it fits on one page
                List<String> alone = pageTexts(table(0, words), paper, orientation, "alone.pdf");
                assertThat(pageOf(alone, FIRST_WORD)).as("%s %s %d words: first line", paper, orientation, words)
                        .isEqualTo(pageOf(alone, LAST_WORD));
                assertThat(pageOf(alone, HEADING)).isEqualTo(pageOf(alone, FIRST_WORD));

                Set<Integer> headingPages = new TreeSet<>();
                boolean tallerThanTheSpaceUnderTheHeading = false;
                for (int fillers = 1; fillers <= 70; fillers++) {
                    List<String> pages = pageTexts(table(fillers, words), paper, orientation, "k.pdf");
                    String context = "%s %s, %d words, %d filler rows".formatted(paper, orientation, words, fillers);

                    int heading = pageOf(pages, HEADING);
                    assertThat(heading).as(context + ": heading printed").isPositive();
                    assertThat(pageOf(pages, FIRST_WORD)).as(context + ": the row starts on the heading's page")
                            .isEqualTo(heading);
                    assertThat(count(pages, "слово")).as(context + ": no line of the row is lost").isEqualTo(words);
                    assertThat(pageOf(pages, LAST_WORD)).as(context + ": the row is complete").isPositive();
                    headingPages.add(heading);
                    // the row did not fit under the heading on the page of the last filler row: it was split or the
                    // whole group moved on
                    int lastFiller = lastPageOf(pages, String.format("ФІЛЕР-%03d", fillers - 1));
                    if (heading > lastFiller || lastPageOf(pages, LAST_WORD) > heading) {
                        tallerThanTheSpaceUnderTheHeading = true;
                    }
                }
                assertThat(headingPages).as("%s %s %d words: the sweep crosses a page boundary", paper, orientation,
                        words).hasSizeGreaterThanOrEqualTo(2);
                assertThat(tallerThanTheSpaceUnderTheHeading)
                        .as("%s %s %d words: the sweep includes a row that does not fit under the heading",
                                paper, orientation, words).isTrue();
            }
        }
    }
}
