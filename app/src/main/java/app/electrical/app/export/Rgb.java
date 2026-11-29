package app.electrical.app.export;

import java.io.IOException;
import org.apache.pdfbox.pdmodel.PDPageContentStream;

/** An RGB colour with 0..1 components, as the PDF content stream takes it. */
record Rgb(float r, float g, float b) {

    static final Rgb BLACK = new Rgb(0, 0, 0);

    /** {@code #rgb} or {@code #rrggbb}. */
    static Rgb of(String hex) {
        String h = hex.startsWith("#") ? hex.substring(1) : hex;
        if (h.length() == 3) {
            h = "" + h.charAt(0) + h.charAt(0) + h.charAt(1) + h.charAt(1) + h.charAt(2) + h.charAt(2);
        }
        return of(Integer.parseInt(h, 16));
    }

    static Rgb of(int rgb) {
        return new Rgb(((rgb >> 16) & 0xff) / 255f, ((rgb >> 8) & 0xff) / 255f, (rgb & 0xff) / 255f);
    }

    void fill(PDPageContentStream cs) throws IOException {
        cs.setNonStrokingColor(r, g, b);
    }

    void stroke(PDPageContentStream cs) throws IOException {
        cs.setStrokingColor(r, g, b);
    }
}
