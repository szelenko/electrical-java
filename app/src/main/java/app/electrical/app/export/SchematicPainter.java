package app.electrical.app.export;

import app.electrical.core.geometry.Drawing;
import app.electrical.core.geometry.Part;
import app.electrical.core.geometry.PathCommand;
import app.electrical.core.geometry.Primitive;
import app.electrical.core.geometry.Style;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;
import org.apache.pdfbox.util.Matrix;

/**
 * Draws the core's {@link Drawing} as vectors into a PDF page: the same primitives the on-screen view maps to JavaFX
 * shapes, in the same order, so the PDF knows no drawing rule of its own. Model units are tenths of a millimetre; the
 * drawing is placed with one transform (scale, y flip, offset), so the content stream stays in model units.
 */
final class SchematicPainter {

    /** Vertical centring of a {@code centred} label by the font's ascent and descent. */
    private static final double HALF = 0.5;

    private final PDPageContentStream cs;
    private final PdfFonts fonts;
    private final Map<String, PDExtendedGraphicsState> opacities = new HashMap<>();

    SchematicPainter(PDPageContentStream cs, PdfFonts fonts) {
        this.cs = cs;
        this.fonts = fonts;
    }

    /**
     * @param k     points per model unit
     * @param e     x of the model origin on the page, in points
     * @param f     y of the model origin on the page (PDF coordinates, y up), in points
     */
    void paint(Drawing drawing, double k, double e, double f) throws IOException {
        cs.saveGraphicsState();
        cs.transform(new Matrix((float) k, 0, 0, (float) -k, (float) e, (float) f));
        for (Part part : drawing.parts()) {
            for (Primitive primitive : part.primitives()) {
                paint(primitive);
            }
        }
        cs.restoreGraphicsState();
    }

    private void paint(Primitive primitive) throws IOException {
        switch (primitive) {
            case Primitive.Rect r -> shape(r.style(), () -> rect(r));
            case Primitive.Circle c -> shape(c.style(), () -> ellipse(c.cx(), c.cy(), c.r(), c.r()));
            case Primitive.Line l -> shape(l.style(), () -> {
                cs.moveTo((float) l.x1(), (float) l.y1());
                cs.lineTo((float) l.x2(), (float) l.y2());
            });
            case Primitive.Polygon p -> shape(p.style(), () -> {
                List<double[]> points = p.points();
                for (int i = 0; i < points.size(); i++) {
                    float x = (float) points.get(i)[0];
                    float y = (float) points.get(i)[1];
                    if (i == 0) {
                        cs.moveTo(x, y);
                    } else {
                        cs.lineTo(x, y);
                    }
                }
                cs.closePath();
            });
            case Primitive.Path p -> shape(p.style(), () -> path(p));
            case Primitive.Label l -> label(l);
            case Primitive.Icon i -> icon(i);
        }
    }

    /** Something that adds a path to the content stream. */
    @FunctionalInterface
    private interface PathBuilder {
        void build() throws IOException;
    }

    private void shape(Style style, PathBuilder builder) throws IOException {
        boolean fill = style.hasFill();
        boolean stroke = style.hasStroke();
        if (!fill && !stroke) {
            return;
        }
        cs.saveGraphicsState();
        applyOpacity(fill ? style.fillOpacity() : 1, stroke ? style.strokeOpacity() : 1);
        if (fill) {
            Rgb.of(style.fill()).fill(cs);
        }
        if (stroke) {
            Rgb.of(style.stroke()).stroke(cs);
            cs.setLineWidth((float) style.strokeWidth());
            if (!style.dash().isEmpty()) {
                float[] pattern = new float[style.dash().size()];
                for (int i = 0; i < pattern.length; i++) {
                    pattern[i] = style.dash().get(i).floatValue();
                }
                cs.setLineDashPattern(pattern, 0);
            }
            cs.setLineCapStyle(style.roundCap() ? 1 : 0);
            cs.setLineJoinStyle(style.roundJoin() ? 1 : 0);
        }
        builder.build();
        if (fill && stroke) {
            cs.fillAndStroke();
        } else if (fill) {
            cs.fill();
        } else {
            cs.stroke();
        }
        cs.restoreGraphicsState();
    }

    private void applyOpacity(double fillOpacity, double strokeOpacity) throws IOException {
        if (fillOpacity >= 1 && strokeOpacity >= 1) {
            return;
        }
        PDExtendedGraphicsState state = opacities.computeIfAbsent(fillOpacity + "/" + strokeOpacity, key -> {
            PDExtendedGraphicsState created = new PDExtendedGraphicsState();
            created.setNonStrokingAlphaConstant((float) fillOpacity);
            created.setStrokingAlphaConstant((float) strokeOpacity);
            return created;
        });
        cs.setGraphicsStateParameters(state);
    }

    private void rect(Primitive.Rect r) throws IOException {
        double rx = Math.min(r.rx(), Math.min(r.w(), r.h()) / 2);
        if (rx <= 0) {
            cs.addRect((float) r.x(), (float) r.y(), (float) r.w(), (float) r.h());
            return;
        }
        double x = r.x();
        double y = r.y();
        double right = x + r.w();
        double bottom = y + r.h();
        cs.moveTo((float) (x + rx), (float) y);
        cs.lineTo((float) (right - rx), (float) y);
        SvgPathData.arc(cs, right - rx, y, rx, rx, false, true, right, y + rx);
        cs.lineTo((float) right, (float) (bottom - rx));
        SvgPathData.arc(cs, right, bottom - rx, rx, rx, false, true, right - rx, bottom);
        cs.lineTo((float) (x + rx), (float) bottom);
        SvgPathData.arc(cs, x + rx, bottom, rx, rx, false, true, x, bottom - rx);
        cs.lineTo((float) x, (float) (y + rx));
        SvgPathData.arc(cs, x, y + rx, rx, rx, false, true, x + rx, y);
        cs.closePath();
    }

    private void ellipse(double cx, double cy, double rx, double ry) throws IOException {
        cs.moveTo((float) (cx + rx), (float) cy);
        SvgPathData.arc(cs, cx + rx, cy, rx, ry, false, true, cx, cy + ry);
        SvgPathData.arc(cs, cx, cy + ry, rx, ry, false, true, cx - rx, cy);
        SvgPathData.arc(cs, cx - rx, cy, rx, ry, false, true, cx, cy - ry);
        SvgPathData.arc(cs, cx, cy - ry, rx, ry, false, true, cx + rx, cy);
        cs.closePath();
    }

    private void path(Primitive.Path p) throws IOException {
        double x = 0;
        double y = 0;
        for (PathCommand command : p.commands()) {
            switch (command) {
                case PathCommand.MoveTo m -> {
                    cs.moveTo((float) m.x(), (float) m.y());
                    x = m.x();
                    y = m.y();
                }
                case PathCommand.LineTo l -> {
                    cs.lineTo((float) l.x(), (float) l.y());
                    x = l.x();
                    y = l.y();
                }
                case PathCommand.ArcTo a -> {
                    SvgPathData.arc(cs, x, y, a.r(), a.r(), false, a.sweep(), a.x(), a.y());
                    x = a.x();
                    y = a.y();
                }
            }
        }
    }

    private void icon(Primitive.Icon icon) throws IOException {
        double s = icon.size() / 24;
        double cos = Math.cos(Math.toRadians(icon.rotation()));
        double sin = Math.sin(Math.toRadians(icon.rotation()));
        cs.saveGraphicsState();
        cs.transform(new Matrix((float) (s * cos), (float) (s * sin), (float) (-s * sin), (float) (s * cos),
                (float) (icon.cx() + 12 * s * (sin - cos)), (float) (icon.cy() - 12 * s * (sin + cos))));
        Rgb.of(icon.fill()).fill(cs);
        SvgPathData.append(cs, icon.path());
        cs.fill();
        cs.restoreGraphicsState();
    }

    private void label(Primitive.Label l) throws IOException {
        boolean bold = l.weight() >= 600;
        PDType0Font font = fonts.of(bold);
        String text = fonts.printable(l.text(), bold);
        if (text.isEmpty()) {
            return;
        }
        double width = fonts.width(text, bold, l.size());
        // Deviation from the web SVG (textLength): compressed only when wider than its target, never stretched.
        double squeeze = l.fitWidth() > 0 && width > l.fitWidth() ? l.fitWidth() / width : 1;
        double shown = width * squeeze;
        double left = switch (l.anchor()) {
            case START -> 0;
            case MIDDLE -> -shown / 2;
            case END -> -shown;
        };
        double baseline = 0;
        if (l.centred()) {
            var descriptor = font.getFontDescriptor();
            double ascent = descriptor.getAscent() / 1000.0;
            double descent = descriptor.getDescent() / 1000.0;
            baseline = (ascent + descent) * HALF * l.size();
        }
        double cos = Math.cos(Math.toRadians(l.rotation()));
        double sin = Math.sin(Math.toRadians(l.rotation()));
        // text space (y up, glyph units) -> model space (y down): scale(squeeze, -1), rotate, translate
        Matrix matrix = new Matrix((float) (squeeze * cos), (float) (squeeze * sin), (float) sin, (float) -cos,
                (float) (l.x() + left * cos - baseline * sin), (float) (l.y() + left * sin + baseline * cos));
        if (l.haloWidth() > 0) {
            draw(bold, text, l.size(), matrix, RenderingMode.FILL_STROKE, Rgb.of(l.haloColour()),
                    Rgb.of(l.haloColour()), l.haloWidth());
        }
        draw(bold, text, l.size(), matrix, RenderingMode.FILL, Rgb.of(l.fill()), null, 0);
    }

    private void draw(boolean bold, String text, double size, Matrix matrix, RenderingMode mode, Rgb fill,
                      Rgb stroke, double strokeWidth) throws IOException {
        cs.saveGraphicsState();
        cs.beginText();
        cs.setRenderingMode(mode);
        fill.fill(cs);
        if (stroke != null) {
            stroke.stroke(cs);
            cs.setLineWidth((float) strokeWidth);
            cs.setLineJoinStyle(1);
        }
        cs.setTextMatrix(matrix);
        fonts.show(cs, text, bold, size);
        cs.endText();
        cs.restoreGraphicsState();
    }
}
