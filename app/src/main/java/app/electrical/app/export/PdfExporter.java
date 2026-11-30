package app.electrical.app.export;

import app.electrical.app.editor.DrawingCaptions;
import app.electrical.app.i18n.Texts;
import app.electrical.core.geometry.Drawing;
import app.electrical.core.geometry.SchematicArt;
import app.electrical.core.geometry.SchematicPalette;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.pdf.ContentTable;
import app.electrical.core.pdf.Orientation;
import app.electrical.core.pdf.PageGeometry;
import app.electrical.core.pdf.Paper;
import app.electrical.core.shortcircuit.Energisation;
import app.electrical.core.shortcircuit.ShortCircuit;
import app.electrical.core.shortcircuit.ShortCircuitChecker;
import java.io.IOException;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Exports the saved panel to a PDF file: the schematic (short circuits marked) and the localised content table, with a
 * stamp. Blocking work: call it off the FX thread.
 */
public final class PdfExporter {

    private static final DateTimeFormatter STAMP_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private PdfExporter() {
    }

    /**
     * @param panel the SAVED panel (the export never shows unsaved edits)
     * @param texts the texts of the export language, taken on the FX thread (the document stays in one language even
     *              if the UI switches meanwhile)
     * @param now   the export moment: the stamp date
     */
    public static void export(Path target, StoredPanel panel, Paper paper, Orientation orientation, Texts texts,
                              ZonedDateTime now) throws IOException {
        PanelContent content = panel.panel().content();
        List<ShortCircuit> shortCircuits = ShortCircuitChecker.check(content);
        Set<String> wireIds = shortCircuits.stream().flatMap(group -> group.wireIds().stream())
                .collect(Collectors.toSet());
        Drawing drawing = SchematicArt.of(content, DrawingCaptions.of(texts), wireIds,
                Energisation.energisedWires(content), SchematicPalette.LIGHT);
        ContentTable.Table table = ContentTable.build(content, shortCircuits, texts, texts.get("panels.view.showTable"));
        PdfDocument.Stamp stamp = new PdfDocument.Stamp(panel.name(), STAMP_DATE.format(now), shortCircuits.size(),
                texts.get("pdf.stamp.page"), texts.get("pdf.stamp.of"), texts.get("pdf.stamp.shortCircuits"));
        PdfDocument.write(target, drawing, table, PageGeometry.of(paper, orientation), stamp);
    }
}
