package app.electrical.app.export;

import app.electrical.core.geometry.Drawing;
import app.electrical.core.pdf.ContentTable;
import app.electrical.core.pdf.PageGeometry;
import app.electrical.core.storage.AtomicFiles;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;

/**
 * Writes the exported document the way the web export lays it out: page 1 the schematic fitted to the printable area,
 * then the content table pages (same paper and orientation), a stamp on every page.
 */
final class PdfDocument {

    private static final double PT_PER_MM = 72 / 25.4;
    /** The web template leaves 1 mm of the printable height unused under the schematic. */
    private static final double SCHEMATIC_SLACK_MM = 1;

    private static final double BODY_PT = 9;
    private static final double H1_PT = 14;
    private static final double H2_PT = 11;
    /** Chromium's normal line height for Noto Sans. */
    private static final double LINE_HEIGHT = 1.36;
    private static final double CELL_PAD_X_MM = 1.5;
    private static final double CELL_PAD_Y_MM = 0.8;
    private static final double BORDER_MM = 0.2;
    private static final double H1_GAP_MM = 4;
    private static final double H2_TOP_MM = 6;
    private static final double H2_BOTTOM_MM = 2;
    private static final Rgb BORDER = Rgb.of(0x888888);

    private static final double STAMP_PT = 6;
    private static final double STAMP_BASELINE_MM = 9;
    private static final Rgb STAMP_COLOUR = Rgb.of(0x333333);
    private static final Rgb STAMP_ALERT = Rgb.of(0xc00000);
    private static final String STAMP_SEPARATOR = " · ";

    /** The stamp texts: panel name, export date, short-circuit count and the localised labels. */
    record Stamp(String panelName, String date, int shortCircuits, String pageLabel, String ofLabel,
                 String shortCircuitsLabel) {
    }

    private final PDDocument document = new PDDocument();
    private final PageGeometry page;
    private final PdfFonts fonts;
    private final List<PDPage> pages = new ArrayList<>();

    private PDPage current;
    private PDPageContentStream stream;
    /** Distance from the page top to the next line, in points. */
    private double y;

    private PdfDocument(PageGeometry page) throws IOException {
        this.page = page;
        this.fonts = PdfFonts.load(document);
    }

    static void write(Path target, Drawing drawing, ContentTable.Table table, PageGeometry page, Stamp stamp)
            throws IOException {
        PdfDocument pdf = new PdfDocument(page);
        try {
            pdf.render(drawing, table, stamp);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            pdf.document.save(bytes);
            AtomicFiles.write(target, "export.", ".tmp", bytes.toByteArray());
        } finally {
            pdf.document.close();
        }
    }

    private void render(Drawing drawing, ContentTable.Table table, Stamp stamp) throws IOException {
        schematicPage(drawing);
        table(table);
        closeStream();
        stamps(stamp);
    }

    // ---- pages ----

    private double pageHeightPt() {
        return page.heightMm() * PT_PER_MM;
    }

    private void newPage() throws IOException {
        closeStream();
        current = new PDPage(new PDRectangle((float) (page.widthMm() * PT_PER_MM), (float) pageHeightPt()));
        document.addPage(current);
        pages.add(current);
        stream = new PDPageContentStream(document, current);
    }

    private void closeStream() throws IOException {
        if (stream != null) {
            stream.close();
            stream = null;
        }
    }

    private void schematicPage(Drawing drawing) throws IOException {
        newPage();
        var bounds = drawing.bounds();
        PageGeometry.Size size = PageGeometry.drawingSize(bounds);
        double boxW = page.printableWidthMm();
        double boxH = page.printableHeightMm() - SCHEMATIC_SLACK_MM;
        // object-fit: contain, centred in the box (enlarges a small drawing as well)
        double scale = Math.min(boxW / size.w(), boxH / size.h());
        double leftMm = PageGeometry.MARGIN_SIDE_MM + (boxW - size.w() * scale) / 2;
        double topMm = PageGeometry.MARGIN_TOP_MM + (boxH - size.h() * scale) / 2;
        double originX = bounds.x() / 10.0 - PageGeometry.DRAWING_PAD_MM;
        double originY = bounds.y() / 10.0 - PageGeometry.DRAWING_PAD_MM;
        double k = scale * PT_PER_MM / 10;
        double e = (leftMm - originX * scale) * PT_PER_MM;
        double f = pageHeightPt() - (topMm - originY * scale) * PT_PER_MM;
        new SchematicPainter(stream, fonts).paint(drawing, k, e, f);
    }

    // ---- table ----

    private double leftPt() {
        return PageGeometry.MARGIN_SIDE_MM * PT_PER_MM;
    }

    private double widthPt() {
        return page.printableWidthMm() * PT_PER_MM;
    }

    private double bottomLimitPt() {
        return pageHeightPt() - PageGeometry.MARGIN_BOTTOM_MM * PT_PER_MM;
    }

    private void table(ContentTable.Table table) throws IOException {
        newPage();
        y = PageGeometry.MARGIN_TOP_MM * PT_PER_MM;
        if (!table.title().isEmpty()) {
            text(table.title(), true, H1_PT, leftPt(), y + H1_PT * LINE_HEIGHT, Rgb.BLACK);
            y += H1_PT * LINE_HEIGHT + H1_GAP_MM * PT_PER_MM;
        }
        boolean first = true;
        for (ContentTable.Section section : table.sections()) {
            List<List<String>> rows = section.rows();
            int columns = rows.stream().mapToInt(List::size).max().orElse(1);
            double headingH = H2_PT * LINE_HEIGHT;
            double firstRowH = rows.isEmpty() ? 0 : rowHeight(rows.get(0), columns);
            boolean heading = !section.heading().isEmpty();
            double top = first && !table.title().isEmpty() ? 0 : H2_TOP_MM * PT_PER_MM;
            if (heading) {
                // a heading stays with the first row of its table
                double need = top + headingH + H2_BOTTOM_MM * PT_PER_MM + firstRowH;
                if (y + need > bottomLimitPt() && y > PageGeometry.MARGIN_TOP_MM * PT_PER_MM + 1) {
                    newPage();
                    y = PageGeometry.MARGIN_TOP_MM * PT_PER_MM;
                    top = 0;
                }
                y += top;
                text(section.heading(), true, H2_PT, leftPt(), y + headingH * 0.8, Rgb.BLACK);
                y += headingH + H2_BOTTOM_MM * PT_PER_MM;
            }
            first = false;
            boolean underHeading = heading;
            for (List<String> row : rows) {
                row(row, columns, underHeading);
                underHeading = false;
            }
        }
    }

    /** Width of one cell: a single-cell row spans the table, otherwise the columns share it equally. */
    private double cellWidth(int cells, int columns) {
        return widthPt() / (cells == 1 ? 1 : columns);
    }

    private double textWidth(double cellWidth) {
        return cellWidth - 2 * CELL_PAD_X_MM * PT_PER_MM;
    }

    private static double lineHeight() {
        return BODY_PT * LINE_HEIGHT;
    }

    private static double padY() {
        return CELL_PAD_Y_MM * PT_PER_MM;
    }

    private List<List<String>> wrapCells(List<String> row, int columns) throws IOException {
        List<List<String>> cells = new ArrayList<>();
        for (String cell : row) {
            cells.add(wrap(cell, textWidth(cellWidth(row.size(), columns))));
        }
        return cells;
    }

    private static int lineCount(List<List<String>> cells) {
        return cells.stream().mapToInt(List::size).max().orElse(1);
    }

    private double rowHeight(List<String> row, int columns) throws IOException {
        return lineCount(wrapCells(row, columns)) * lineHeight() + 2 * padY();
    }

    /**
     * Draws a row. A row stays whole on one page when it fits on a page; a taller one is split between lines onto
     * the following pages, never drawn past the bottom margin. The first row under a heading is never moved away from
     * it: when it does not fit under the heading it is split there instead, so a heading is never left alone.
     */
    private void row(List<String> row, int columns, boolean underHeading) throws IOException {
        List<List<String>> cells = wrapCells(row, columns);
        int total = lineCount(cells);
        int pageLines = linesFitting(PageGeometry.MARGIN_TOP_MM * PT_PER_MM);
        int done = 0;
        while (done < total) {
            int remaining = total - done;
            int fit = linesFitting(y);
            boolean atPageTop = y <= PageGeometry.MARGIN_TOP_MM * PT_PER_MM + 1
                    || (underHeading && done == 0 && fit >= 1);
            if (fit < remaining && !atPageTop && (remaining <= pageLines || fit < 1)) {
                newPage();
                y = PageGeometry.MARGIN_TOP_MM * PT_PER_MM;
                continue;
            }
            int count = Math.max(1, Math.min(remaining, fit));
            rowPart(cells, row.size(), columns, done, count);
            y += count * lineHeight() + 2 * padY();
            done += count;
            if (done < total) {
                newPage();
                y = PageGeometry.MARGIN_TOP_MM * PT_PER_MM;
            }
        }
    }

    /** How many text lines of a row starting at {@code top} fit above the bottom limit (0 or less when none). */
    private int linesFitting(double top) {
        return (int) Math.floor((bottomLimitPt() - top - 2 * padY()) / lineHeight());
    }

    private void rowPart(List<List<String>> cells, int cellCount, int columns, int firstLine, int lines)
            throws IOException {
        double width = cellWidth(cellCount, columns);
        double height = lines * lineHeight() + 2 * padY();
        stream.saveGraphicsState();
        BORDER.stroke(stream);
        stream.setLineWidth((float) (BORDER_MM * PT_PER_MM));
        for (int c = 0; c < cells.size(); c++) {
            double x = leftPt() + c * width;
            stream.addRect((float) x, (float) (pageHeightPt() - y - height), (float) width, (float) height);
            stream.stroke();
            double lineY = y + padY();
            List<String> all = cells.get(c);
            for (int i = firstLine; i < Math.min(all.size(), firstLine + lines); i++) {
                text(all.get(i), false, BODY_PT, x + CELL_PAD_X_MM * PT_PER_MM,
                        lineY + lineHeight() * 0.78, Rgb.BLACK);
                lineY += lineHeight();
            }
        }
        stream.restoreGraphicsState();
    }

    /** Greedy word wrap; a word wider than the line is broken anywhere (the web table's {@code overflow-wrap: anywhere}). */
    private List<String> wrap(String text, double maxWidth) throws IOException {
        String clean = fonts.printable(text, false);
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : clean.split(" ", -1)) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (fonts.width(candidate, false, BODY_PT) <= maxWidth) {
                line = new StringBuilder(candidate);
                continue;
            }
            if (!line.isEmpty()) {
                lines.add(line.toString());
                line = new StringBuilder();
            }
            String rest = word;
            while (fonts.width(rest, false, BODY_PT) > maxWidth && rest.codePointCount(0, rest.length()) > 1) {
                int end = rest.length();
                while (end > 1 && fonts.width(rest.substring(0, end), false, BODY_PT) > maxWidth) {
                    end = rest.offsetByCodePoints(end, -1);
                }
                lines.add(rest.substring(0, end));
                rest = rest.substring(end);
            }
            line = new StringBuilder(rest);
        }
        lines.add(line.toString());
        return lines;
    }

    /** Text with its baseline {@code baselineFromTop} points below the page top. */
    private void text(String text, boolean bold, double size, double x, double baselineFromTop, Rgb colour)
            throws IOException {
        String clean = fonts.printable(text, bold);
        if (clean.isEmpty()) {
            return;
        }
        stream.beginText();
        colour.fill(stream);
        stream.newLineAtOffset((float) x, (float) (pageHeightPt() - baselineFromTop));
        fonts.show(stream, clean, bold, size);
        stream.endText();
    }

    // ---- stamp ----

    private void stamps(Stamp stamp) throws IOException {
        int total = pages.size();
        double baseline = pageHeightPt() - (page.heightMm() - STAMP_BASELINE_MM) * PT_PER_MM;
        for (int i = 0; i < total; i++) {
            try (PDPageContentStream cs = new PDPageContentStream(document, pages.get(i),
                    PDPageContentStream.AppendMode.APPEND, true, true)) {
                stream = cs;
                String right = fonts.printable(stamp.pageLabel() + " " + (i + 1) + " " + stamp.ofLabel() + " " + total,
                        false);
                double rightX = leftPt() + widthPt() - fonts.width(right, false, STAMP_PT);
                String alert = fonts.printable(stamp.shortCircuits() > 0
                        ? STAMP_SEPARATOR + stamp.shortCircuitsLabel() + ": " + stamp.shortCircuits() : "", false);
                String date = fonts.printable(STAMP_SEPARATOR + stamp.date(), false);
                double room = rightX - leftPt() - fonts.width(date + alert, false, STAMP_PT) - STAMP_PT;
                String left = fit(stamp.panelName(), room) + date;
                stamp(left, leftPt(), baseline, STAMP_COLOUR);
                if (!alert.isEmpty()) {
                    stamp(alert, leftPt() + fonts.width(left, false, STAMP_PT), baseline, STAMP_ALERT);
                }
                stamp(right, rightX, baseline, STAMP_COLOUR);
            }
        }
        stream = null;
    }

    /** Draws printable text. */
    private void stamp(String printable, double x, double baselinePdf, Rgb colour) throws IOException {
        stream.beginText();
        colour.fill(stream);
        stream.newLineAtOffset((float) x, (float) baselinePdf);
        fonts.show(stream, printable, false, STAMP_PT);
        stream.endText();
    }

    /** The name cut with «…» so that it fits {@code room} points. */
    private String fit(String name, double room) throws IOException {
        String clean = fonts.printable(name, false);
        if (fonts.width(clean, false, STAMP_PT) <= room) {
            return clean;
        }
        String cut = clean;
        while (!cut.isEmpty() && fonts.width(cut + "…", false, STAMP_PT) > room) {
            cut = cut.substring(0, cut.offsetByCodePoints(cut.length(), -1));
        }
        return cut + "…";
    }
}
