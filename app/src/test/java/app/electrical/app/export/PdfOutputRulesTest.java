package app.electrical.app.export;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import app.electrical.app.i18n.Messages;
import app.electrical.app.testing.Sample;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import app.electrical.core.pdf.Orientation;
import app.electrical.core.pdf.Paper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSNumber;
import org.apache.pdfbox.pdfparser.PDFStreamParser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * What ends up inside the exported PDF (parsed back with PDFBox): fonts, text, number formats, stamp, pagination,
 * short-circuit marking and the atomic write. Complements {@link PdfExporterTest}.
 */
class PdfOutputRulesTest {

    private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 11, 28, 23, 54, 0, 0, ZoneId.of("UTC"));
    private static final double PT_PER_MM = 72 / 25.4;

    @TempDir
    Path dir;

    private final Messages messages = new Messages();

    private Path export(StoredPanel panel, Paper paper, Orientation orientation, String file) throws IOException {
        Path target = dir.resolve(file);
        PdfExporter.export(target, panel, paper, orientation, messages.texts(), NOW);
        return target;
    }

    private Path export(PanelContent content, String file) throws IOException {
        return export(Sample.stored("Щит", content), Paper.A4, Orientation.PORTRAIT, file);
    }

    private static String text(Path pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            return new PDFTextStripper().getText(document);
        }
    }

    private static String pageText(Path pdf, int page) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setStartPage(page);
            stripper.setEndPage(page);
            return stripper.getText(document);
        }
    }

    private static int pages(Path pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            return document.getNumberOfPages();
        }
    }

    /** Sample content with the input cable's rating and many extra wires between its two sources and the breaker. */
    private static PanelContent withManyWires(int count) {
        PanelContent base = Sample.content();
        List<Wire> wires = new ArrayList<>(base.wires());
        for (int i = 0; i < count; i++) {
            wires.add(new Wire(String.format("00000000-0000-4000-8000-%012d", 1000 + i), WireColour.BLUE,
                    CrossSection.MM2_1_5, new Endpoint.CableWireRef(Sample.CABLE_WIRE_2),
                    new Endpoint.PoleTerminal(Sample.DEVICE, 1, PoleSide.OUTPUT), List.of()));
        }
        return new PanelContent(base.railWidthModules(), base.inputCableSide(), base.outputCableSide(),
                base.inputCables(), base.outputCables(), base.terminalRow(), base.bottomTerminalRow(), base.rails(),
                wires);
    }

    // ---- fonts ----

    @Test
    void everyFontOfEveryPageIsEmbeddedAsANotoSubset() throws IOException {
        Path pdf = export(Sample.content(), "fonts.pdf");

        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            int seen = 0;
            for (PDPage page : document.getPages()) {
                for (COSName name : page.getResources().getFontNames()) {
                    PDFont font = page.getResources().getFont(name);
                    seen++;
                    assertThat(font.isEmbedded()).as(font.getName()).isTrue();
                    assertThat(font.getName()).matches("[A-Z]{6}\\+Noto.*");
                }
            }
            assertThat(seen).isPositive();
        }
    }

    @Test
    void theEmbeddedFontsDoNotIncludeTheWholeTypeface() throws IOException {
        Path pdf = export(Sample.content(), "size.pdf");

        // a full Noto Sans is several hundred KB; subsets of a one-page panel stay small
        assertThat(Files.size(pdf)).isLessThan(600_000);
    }

    // ---- text ----

    @Test
    void cyrillicTextIsExtractableFromTheTablePages() throws IOException {
        Path pdf = export(Sample.content(), "text.pdf");

        assertThat(text(pdf)).contains("Вхідні кабелі").contains("Кабель 1").contains("Щит");
    }

    @Test
    void theTableRowsCarryTheCableAndWireTexts() throws IOException {
        String text = text(export(Sample.content(), "rows.pdf"));

        assertThat(text).contains("Провід 1: коричневий").contains("Провід 2: синій");
        assertThat(text).contains("Проводи щита").contains("Рейка 1");
    }

    @Test
    void theRatingDecimalFollowsTheExportLanguage() throws IOException {
        PanelContent base = Sample.content();
        InputCable cable = new InputCable(base.inputCables().get(0).id(), "", 2300, 5000, 250,
                base.inputCables().get(0).wires());
        PanelContent content = new PanelContent(base.railWidthModules(), CableSide.TOP, CableSide.BOTTOM, List.of(cable),
                List.of(), List.of(), List.of(), base.rails(), base.wires());

        String uk = text(export(content, "uk.pdf"));
        messages.setLocale(Messages.EN);
        String en = text(export(content, "en.pdf"));

        assertThat(uk).contains("230 В / 50 Гц / 2,5 мм²");
        assertThat(en).contains("230 V / 50 Hz / 2.5 mm²");
    }

    @Test
    void aPanelWireCrossSectionDecimalFollowsTheExportLanguage() throws IOException {
        String uk = text(export(Sample.content(), "wire-uk.pdf"));

        assertThat(uk).contains("2,5 мм²");
    }

    // ---- paper and pages ----

    @Test
    void everyPageHasThePaperSizeAndOrientationOfTheRequest() throws IOException {
        StoredPanel panel = Sample.stored("P", withManyWires(60));
        Object[][] cases = {{Paper.A4, Orientation.LANDSCAPE, 297.0, 210.0}, {Paper.A3, Orientation.PORTRAIT, 297.0, 420.0},
                {Paper.A4, Orientation.PORTRAIT, 210.0, 297.0}, {Paper.A3, Orientation.LANDSCAPE, 420.0, 297.0}};
        for (Object[] c : cases) {
            Path pdf = export(panel, (Paper) c[0], (Orientation) c[1], c[0] + "-" + c[1] + ".pdf");
            try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
                assertThat(document.getNumberOfPages()).isGreaterThanOrEqualTo(2);
                for (PDPage page : document.getPages()) {
                    assertThat((double) page.getMediaBox().getWidth()).isCloseTo((double) c[2] * PT_PER_MM, within(1.0));
                    assertThat((double) page.getMediaBox().getHeight()).isCloseTo((double) c[3] * PT_PER_MM, within(1.0));
                }
            }
        }
    }

    /** Body text (table pages only) of an export of {@code withManyWires(200)}. */
    private List<TextPosition> tableBodyText(Path pdf, double[] pageSizePt) throws IOException {
        List<TextPosition> body = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            pageSizePt[0] = document.getPage(0).getMediaBox().getWidth();
            pageSizePt[1] = document.getPage(0).getMediaBox().getHeight();
            PDFTextStripper stripper = new PDFTextStripper() {
                @Override
                protected void processTextPosition(TextPosition position) {
                    // page 1 is the schematic (its texts scale with the drawing); the table starts on page 2
                    if (getCurrentPageNo() > 1 && position.getFontSizeInPt() > 7) {
                        body.add(position);
                    }
                    super.processTextPosition(position);
                }
            };
            stripper.getText(document);
        }
        return body;
    }

    @Test
    void noTableTextLeavesThePageSideways() throws IOException {
        Path pdf = export(withManyWires(200), "wide.pdf");
        double[] size = new double[2];

        List<TextPosition> body = tableBodyText(pdf, size);

        assertThat(body).isNotEmpty();
        assertThat(body).allSatisfy(p -> {
            assertThat((double) p.getXDirAdj()).isGreaterThanOrEqualTo(PT_PER_MM * 10 - 1);
            assertThat((double) (p.getXDirAdj() + p.getWidthDirAdj())).isLessThanOrEqualTo(size[0] - PT_PER_MM * 10 + 1);
        });
    }

    @Test
    void aLongTableContinuesOnFurtherPages() throws IOException {
        Path pdf = export(withManyWires(200), "long.pdf");

        assertThat(pages(pdf)).isGreaterThanOrEqualTo(5);
        for (int page = 2; page < pages(pdf); page++) {
            assertThat(pageText(pdf, page).split("№").length - 1).as("rows on page " + page).isBetween(1, 60);
        }
    }

    @Test
    void noTableTextIsDrawnPastTheBottomMargin() throws IOException {
        Path pdf = export(withManyWires(200), "margin.pdf");
        double[] size = new double[2];

        List<TextPosition> body = tableBodyText(pdf, size);

        double bottomLimit = size[1] - 18 * PT_PER_MM;
        assertThat(body).isNotEmpty();
        assertThat(body).allSatisfy(p -> assertThat((double) p.getYDirAdj()).isLessThanOrEqualTo(bottomLimit + 1));
        // the cell borders obey the same margin: the bottom edge of every table rectangle lies above it
        List<double[]> rectangles = tableRectangles(pdf);
        assertThat(rectangles).as("table cell borders").isNotEmpty();
        assertThat(rectangles).allSatisfy(r -> assertThat(r[1]).as("bottom edge of a cell border (PDF y)")
                .isGreaterThanOrEqualTo(18 * PT_PER_MM - 1));
    }

    /** Rectangles ({@code x, y, width, height} in PDF space) drawn on the table pages (page 2 on). */
    private static List<double[]> tableRectangles(Path pdf) throws IOException {
        List<double[]> found = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            for (int page = 1; page < document.getNumberOfPages(); page++) {
                List<Float> operands = new ArrayList<>();
                for (Object token : new PDFStreamParser(document.getPage(page)).parse()) {
                    if (token instanceof Operator op) {
                        if (op.getName().equals("re") && operands.size() == 4) {
                            found.add(new double[] {operands.get(0), operands.get(1), operands.get(2),
                                    operands.get(3)});
                        }
                        operands.clear();
                    } else if (token instanceof COSNumber number) {
                        operands.add(number.floatValue());
                    }
                }
            }
        }
        return found;
    }

    @Test
    void theWireSectionOfALongTableNamesAllItsWires() throws IOException {
        String text = text(export(withManyWires(200), "all.pdf"));

        assertThat(text).contains("201 провід");
        assertThat(text.split("№").length - 1).isEqualTo(201);
    }

    // ---- stamp ----

    @Test
    void theStampOfEveryPageNamesThePageAndTheTotal() throws IOException {
        Path pdf = export(withManyWires(80), "stamp.pdf");
        int total = pages(pdf);

        assertThat(total).isGreaterThanOrEqualTo(3);
        for (int page = 1; page <= total; page++) {
            String text = pageText(pdf, page);
            assertThat(text).contains("Сторінка " + page + " з " + total).contains("Щит").contains("28.11.2026 23:54");
        }
    }

    @Test
    void theStampShowsTheShortCircuitCountOnlyWhenThereAreAny() throws IOException {
        String shorted = pageText(export(Sample.stored("P", Sample.shortCircuit()), Paper.A4, Orientation.PORTRAIT,
                "sc.pdf"), 1);
        String clean = pageText(export(Sample.content(), "ok.pdf"), 1);

        assertThat(shorted).contains("Коротких замикань: 1");
        assertThat(clean).doesNotContain("Коротких замикань");
    }

    // ---- short-circuit marking ----

    private static boolean hasMagentaStroke(Path pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            List<Object> tokens = new PDFStreamParser(document.getPage(0)).parse();
            List<Float> operands = new ArrayList<>();
            for (Object token : tokens) {
                if (token instanceof Operator op) {
                    if (op.getName().equals("RG") && operands.size() == 3 && Math.abs(operands.get(0) - 1) < 0.01
                            && Math.abs(operands.get(1)) < 0.01 && Math.abs(operands.get(2) - 1) < 0.01) {
                        return true;
                    }
                    operands.clear();
                } else if (token instanceof COSNumber number) {
                    operands.add(number.floatValue());
                }
            }
            return false;
        }
    }

    @Test
    void aShortCircuitWireIsMarkedWithTheMagentaHaloOnTheSchematicPage() throws IOException {
        Path shorted = export(Sample.stored("P", Sample.shortCircuit()), Paper.A4, Orientation.PORTRAIT, "m1.pdf");
        Path clean = export(Sample.content(), "m2.pdf");

        assertThat(hasMagentaStroke(shorted)).isTrue();
        assertThat(hasMagentaStroke(clean)).isFalse();
    }

    // ---- atomic write ----

    @Test
    void aFailedWriteLeavesNoTempFileAndKeepsTheExistingTarget() throws IOException {
        Path target = dir.resolve("blocked.pdf");
        Files.createDirectory(target);
        Files.writeString(target.resolve("keep.txt"), "x");

        assertThatThrownBy(() -> PdfExporter.export(target, Sample.stored("P", Sample.content()), Paper.A4,
                Orientation.PORTRAIT, messages.texts(), NOW)).isInstanceOf(IOException.class);

        assertThat(target.resolve("keep.txt")).hasContent("x");
        try (var names = Files.list(dir)) {
            assertThat(names.map(p -> p.getFileName().toString())).containsExactly("blocked.pdf");
        }
    }

    @Test
    void aSuccessfulExportReplacesAnOldFileWithACompleteDocumentAndLeavesNoTempFile() throws IOException {
        Path target = dir.resolve("replace.pdf");
        Files.writeString(target, "old");

        PdfExporter.export(target, Sample.stored("P", Sample.content()), Paper.A4, Orientation.PORTRAIT,
                messages.texts(), NOW);

        assertThat(Files.readAllBytes(target)).startsWith("%PDF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        assertThat(pages(target)).isGreaterThanOrEqualTo(1);
        assertThat(text(target)).contains("Вхідні кабелі");
        try (var names = Files.list(dir)) {
            assertThat(names.map(p -> p.getFileName().toString())).containsExactly("replace.pdf");
        }
    }

    // ---- pagination rules ----

    private static final Object[][] SHEETS = {{Paper.A4, Orientation.PORTRAIT}, {Paper.A3, Orientation.LANDSCAPE}};

    private static String uuid(int n) {
        return String.format("00000000-0000-4000-8000-%012d", n);
    }

    /** Sample panel with {@code inputs} extra one-wire input cables and an output cable with a 5-line description. */
    private static PanelContent withRowsBeforeAnOutput(int inputs) {
        PanelContent base = Sample.content();
        List<InputCable> cables = new ArrayList<>(base.inputCables());
        for (int i = 0; i < inputs; i++) {
            cables.add(new InputCable(uuid(2000 + i), "", 2300, 5000, 400,
                    List.of(new app.electrical.core.model.CableWire(uuid(3000 + i), WireColour.BROWN))));
        }
        String description = ("ЯЯЯЯЯЯЯЯ ").repeat(40).trim();
        var output = new app.electrical.core.model.OutputCable(uuid(4000), "", description,
                app.electrical.core.model.OutputLoad.SOCKET,
                List.of(new app.electrical.core.model.CableWire(uuid(4001), WireColour.BLUE)));
        return new PanelContent(base.railWidthModules(), base.inputCableSide(), base.outputCableSide(), cables,
                List.of(output), base.terminalRow(), base.bottomTerminalRow(), base.rails(), base.wires());
    }

    /** Page numbers (1-based) whose text contains the marker. */
    private static List<Integer> pagesContaining(Path pdf, String marker) throws IOException {
        List<Integer> found = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            for (int page = 1; page <= document.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                if (stripper.getText(document).contains(marker)) {
                    found.add(page);
                }
            }
        }
        return found;
    }

    @Test
    void aMultiLineRowThatDoesNotFitTheRestOfThePageMovesWholeToTheNextPage() throws IOException {
        for (Object[] sheet : SHEETS) {
            java.util.Set<Integer> pagesSeen = new java.util.TreeSet<>();
            for (int k = 0; k <= 60; k += 1) {
                Path pdf = export(Sample.stored("P", withRowsBeforeAnOutput(k)), (Paper) sheet[0],
                        (Orientation) sheet[1], "mv-" + k + ".pdf");
                List<Integer> pages = pagesContaining(pdf, "ЯЯЯЯЯЯЯЯ");
                assertThat(pages).as("%s %s, %d cables before: the description row stays whole", sheet[0], sheet[1], k)
                        .hasSize(1);
                pagesSeen.add(pages.get(0));
            }
            // the sweep crosses a page boundary, so the row moved at least once
            assertThat(pagesSeen).as("%s %s", sheet[0], sheet[1]).hasSizeGreaterThanOrEqualTo(2);
        }
    }

    @Test
    void aSectionHeadingNeverStaysAloneAtThePageBottom() throws IOException {
        for (Object[] sheet : SHEETS) {
            java.util.Set<Integer> headingPages = new java.util.TreeSet<>();
            for (int k = 0; k <= 60; k += 1) {
                Path pdf = export(Sample.stored("P", withRowsBeforeAnOutput(k)), (Paper) sheet[0],
                        (Orientation) sheet[1], "hd-" + k + ".pdf");
                List<Integer> heading = pagesContaining(pdf, "Вихідні кабелі");
                List<Integer> firstRow = pagesContaining(pdf, "Розташування: знизу");
                assertThat(heading).as("%s %s, %d cables before", sheet[0], sheet[1], k).isEqualTo(firstRow)
                        .hasSize(1);
                headingPages.add(heading.get(0));
            }
            assertThat(headingPages).as("%s %s", sheet[0], sheet[1]).hasSizeGreaterThanOrEqualTo(2);
        }
    }

    @Test
    void aRowTallerThanAPageSplitsAcrossPagesWithoutLosingALine() throws IOException {
        PanelContent base = Sample.content();
        InputCable tall = new InputCable(uuid(2500), "Ж".repeat(600), 2300, 5000, 400,
                java.util.stream.IntStream.range(0, 9)
                        .mapToObj(i -> new app.electrical.core.model.CableWire(uuid(2600 + i), WireColour.BROWN))
                        .toList());
        PanelContent content = new PanelContent(base.railWidthModules(), base.inputCableSide(), base.outputCableSide(),
                List.of(tall), List.of(), base.terminalRow(), base.bottomTerminalRow(), base.rails(), base.wires());
        var table = app.electrical.core.pdf.ContentTable.build(content, List.of(), messages.texts(), "T");
        long expected = table.sections().stream().flatMap(sec -> sec.rows().stream()).flatMap(List::stream)
                .flatMapToInt(String::codePoints).filter(cp -> cp == 'Ж').count();
        assertThat(expected).isGreaterThan(400);

        for (Object[] sheet : SHEETS) {
            Path pdf = export(Sample.stored("P", content), (Paper) sheet[0], (Orientation) sheet[1], "tall.pdf");
            double[] size = new double[2];
            List<TextPosition> body = tableBodyText(pdf, size);

            // page 1 is the schematic, whose cable box shows the (truncated) label as well
            List<Integer> tablePages = pagesContaining(pdf, "Ж").stream().filter(pg -> pg > 1).toList();
            if (sheet[0] == Paper.A4) {
                // on A3 landscape the wider columns make the same row shorter than a page: it must only print whole
                assertThat(tablePages.size()).as("%s %s", sheet[0], sheet[1]).isGreaterThanOrEqualTo(2);
            }
            long printed = 0;
            for (int pg : tablePages) {
                printed += pageText(pdf, pg).chars().filter(c -> c == 'Ж').count();
            }
            assertThat(printed).as("%s %s: no line lost", sheet[0], sheet[1]).isEqualTo(expected);
            double bottomLimit = size[1] - 18 * PT_PER_MM;
            assertThat(body).allSatisfy(p -> assertThat((double) p.getYDirAdj()).isLessThanOrEqualTo(bottomLimit + 1));
        }
    }

    @Test
    void thePageTotalOfTheStampIsRightOnEveryPageOfALongTable() throws IOException {
        for (Object[] sheet : SHEETS) {
            Path pdf = export(Sample.stored("P", withManyWires(200)), (Paper) sheet[0], (Orientation) sheet[1],
                    "total.pdf");
            int total = pages(pdf);

            assertThat(total).as("%s %s", sheet[0], sheet[1]).isGreaterThanOrEqualTo(4);
            for (int page = 1; page <= total; page++) {
                assertThat(pageText(pdf, page)).contains("Сторінка " + page + " з " + total);
            }
            assertThat(text(pdf)).doesNotContain("з " + (total + 1));
        }
    }
}
