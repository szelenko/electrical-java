package app.electrical.app.export;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

/**
 * The embedded fonts of an export: Noto Sans (SIL OFL, the web export's font) regular and bold, and two small Noto
 * subsets (Math, Symbols 2) for symbols the text font lacks (arrows, comparison signs, bullets). All are
 * subset-embedded. Text is split into runs, each set in the first font that has all its glyphs; a character no font
 * has (emoji, right-to-left scripts) is shown as {@code ?}.
 */
final class PdfFonts {

    /** A piece of text set in one font. */
    record Run(PDType0Font font, String text) {
    }

    private static final String BASE = "fonts/";
    private static final String REPLACEMENT = "?";
    /** Control characters and any whitespace (also line breaks) become one space. */
    private static final Pattern SPACING = Pattern.compile("[\\s\\p{Cntrl}]+");

    private final PDType0Font regular;
    private final PDType0Font bold;
    private final List<PDType0Font> fallbacks;
    private final Map<PDType0Font, Map<Integer, Boolean>> glyphs = new IdentityHashMap<>();

    private PdfFonts(PDType0Font regular, PDType0Font bold, List<PDType0Font> fallbacks) {
        this.regular = regular;
        this.bold = bold;
        this.fallbacks = fallbacks;
    }

    static PdfFonts load(PDDocument document) throws IOException {
        return new PdfFonts(load(document, "NotoSans-Regular.ttf"), load(document, "NotoSans-Bold.ttf"),
                List.of(load(document, "NotoSansMath-Subset.ttf"), load(document, "NotoSansSymbols2-Subset.ttf")));
    }

    private static PDType0Font load(PDDocument document, String name) throws IOException {
        try (InputStream in = PdfFonts.class.getResourceAsStream(BASE + name)) {
            if (in == null) {
                throw new IOException("Missing font resource " + name);
            }
            return PDType0Font.load(document, in, true);
        }
    }

    PDType0Font of(boolean bold) {
        return bold ? this.bold : this.regular;
    }

    /** The text as it is printed: spacing normalised, every character no font has replaced by {@code ?}. */
    String printable(String text, boolean bold) {
        PDType0Font primary = of(bold);
        StringBuilder out = new StringBuilder(text.length());
        SPACING.matcher(text).replaceAll(" ").codePoints().forEach(cp -> {
            if (pick(primary, cp) == null) {
                out.append(REPLACEMENT);
            } else {
                out.appendCodePoint(cp);
            }
        });
        return out.toString();
    }

    /** The runs of text already made {@linkplain #printable printable}. */
    List<Run> runs(String printable, boolean bold) {
        PDType0Font primary = of(bold);
        List<Run> runs = new ArrayList<>();
        PDType0Font current = null;
        StringBuilder piece = new StringBuilder();
        for (int i = 0; i < printable.length(); ) {
            int cp = printable.codePointAt(i);
            i += Character.charCount(cp);
            PDType0Font font = pick(primary, cp);
            if (font == null) {
                font = primary;
            }
            if (font != current && !piece.isEmpty()) {
                runs.add(new Run(current, piece.toString()));
                piece.setLength(0);
            }
            current = font;
            piece.appendCodePoint(cp);
        }
        if (!piece.isEmpty()) {
            runs.add(new Run(current, piece.toString()));
        }
        return runs;
    }

    /** Width in points of printable text. */
    double width(String printable, boolean bold, double size) throws IOException {
        double units = 0;
        for (Run run : runs(printable, bold)) {
            units += run.font().getStringWidth(run.text());
        }
        return units / 1000.0 * size;
    }

    /** Shows printable text inside a text object, switching fonts per run. */
    void show(PDPageContentStream cs, String printable, boolean bold, double size) throws IOException {
        for (Run run : runs(printable, bold)) {
            cs.setFont(run.font(), (float) size);
            cs.showText(run.text());
        }
    }

    private PDType0Font pick(PDType0Font primary, int codePoint) {
        if (hasGlyph(primary, codePoint)) {
            return primary;
        }
        for (PDType0Font fallback : fallbacks) {
            if (hasGlyph(fallback, codePoint)) {
                return fallback;
            }
        }
        return null;
    }

    private boolean hasGlyph(PDType0Font font, int codePoint) {
        return glyphs.computeIfAbsent(font, f -> new HashMap<>()).computeIfAbsent(codePoint, cp -> {
            try {
                font.encode(new String(Character.toChars(cp)));
                return true;
            } catch (IOException | IllegalArgumentException e) {
                return false;
            }
        });
    }
}
