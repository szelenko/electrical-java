package app.electrical.app.export;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import app.electrical.app.i18n.Messages;
import app.electrical.app.testing.Sample;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.pdf.Orientation;
import app.electrical.core.pdf.Paper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The PDF export of a saved panel: files are parseable, sized for the chosen paper, stamped, written atomically. */
class PdfExporterTest {

    private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 11, 28, 23, 54, 0, 0, ZoneId.of("UTC"));

    @TempDir
    Path dir;

    private final Messages messages = new Messages();

    private Path export(StoredPanel panel, Paper paper, Orientation orientation, String file) throws IOException {
        Path target = dir.resolve(file);
        PdfExporter.export(target, panel, paper, orientation, messages.texts(), NOW);
        return target;
    }

    private static String text(Path pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            return new PDFTextStripper().getText(document);
        }
    }

    @Test
    void theExportedFileIsAParseablePdfWithTheSchematicPage() throws IOException {
        Path pdf = export(Sample.stored("Щит 1", Sample.content()), Paper.A4, Orientation.PORTRAIT, "a.pdf");

        assertThat(Files.readAllBytes(pdf)).startsWith("%PDF-".getBytes(StandardCharsets.US_ASCII));
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            assertThat(document.getNumberOfPages()).isGreaterThanOrEqualTo(1);
        }
    }

    @Test
    void thePageSizeFollowsPaperAndOrientation() throws IOException {
        StoredPanel panel = Sample.stored("P", Sample.content());
        Path a4 = export(panel, Paper.A4, Orientation.PORTRAIT, "a4.pdf");
        Path a3 = export(panel, Paper.A3, Orientation.LANDSCAPE, "a3.pdf");

        try (PDDocument four = Loader.loadPDF(a4.toFile()); PDDocument three = Loader.loadPDF(a3.toFile())) {
            var small = four.getPage(0).getMediaBox();
            var large = three.getPage(0).getMediaBox();
            assertThat((double) small.getWidth()).isCloseTo(210 / 25.4 * 72, within(1.0));
            assertThat((double) small.getHeight()).isCloseTo(297 / 25.4 * 72, within(1.0));
            assertThat((double) large.getWidth()).isCloseTo(420 / 25.4 * 72, within(1.0));
            assertThat((double) large.getHeight()).isCloseTo(297 / 25.4 * 72, within(1.0));
        }
    }

    @Test
    void everyPageCarriesTheStampWithNameDateAndPageNumbers() throws IOException {
        Path pdf = export(Sample.stored("Щит 1", Sample.content()), Paper.A4, Orientation.LANDSCAPE, "s.pdf");

        String text = text(pdf);

        assertThat(text).contains("Щит 1").contains("28.11.2026 23:54").contains("Сторінка 1 з");
    }

    @Test
    void theTablePagesHaveTheLocalisedContent() throws IOException {
        Path pdf = export(Sample.stored("P", Sample.content()), Paper.A4, Orientation.PORTRAIT, "t.pdf");

        assertThat(text(pdf)).contains("Q1");
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            assertThat(document.getNumberOfPages()).isGreaterThanOrEqualTo(2);
        }
    }

    @Test
    void theExportLanguageComesFromTheGivenTexts() throws IOException {
        messages.setLocale(Messages.EN);

        Path pdf = export(Sample.stored("Panel", Sample.content()), Paper.A4, Orientation.PORTRAIT, "en.pdf");

        assertThat(text(pdf)).contains("Page 1 of").doesNotContain("Сторінка");
    }

    @Test
    void aShortCircuitIsCountedInTheStampOnlyWhenThereIsOne() throws IOException {
        String clean = text(export(Sample.stored("P", Sample.content()), Paper.A4, Orientation.PORTRAIT, "c.pdf"));
        String shorted = text(export(Sample.stored("P", Sample.shortCircuit()), Paper.A4, Orientation.PORTRAIT, "k.pdf"));

        assertThat(clean).doesNotContain("Коротких замикань");
        assertThat(shorted).contains("Коротких замикань");
    }

    @Test
    void anExistingFileIsReplacedAndNoTempFileRemains() throws IOException {
        Path target = dir.resolve("same.pdf");
        Files.writeString(target, "old");

        PdfExporter.export(target, Sample.stored("P", Sample.content()), Paper.A4, Orientation.PORTRAIT,
                messages.texts(), NOW);

        assertThat(Files.readAllBytes(target)).startsWith("%PDF-".getBytes(StandardCharsets.US_ASCII));
        try (var names = Files.list(dir)) {
            assertThat(names.map(p -> p.getFileName().toString())).containsExactly("same.pdf");
        }
    }

    @Test
    void aMissingTargetFolderIsAnIoErrorAndLeavesNothingBehind() throws IOException {
        Path target = dir.resolve("missing").resolve("x.pdf");

        assertThatThrownBy(() -> PdfExporter.export(target, Sample.stored("P", Sample.content()), Paper.A4,
                Orientation.PORTRAIT, messages.texts(), NOW)).isInstanceOf(IOException.class);

        assertThat(dir.resolve("missing")).doesNotExist();
    }

    @Test
    void aPanelNameWithUnprintableCharactersStillExports() throws IOException {
        Path pdf = export(Sample.stored("Щит 😀 \"x\" & <y>", Sample.content()), Paper.A4,
                Orientation.PORTRAIT, "u.pdf");

        assertThat(text(pdf)).contains("Щит ?");
    }
}
