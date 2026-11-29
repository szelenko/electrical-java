package app.electrical.app.export;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.pdmodel.PDPageContentStream;

/** Draws SVG path data (the icon paths) into a content stream: M L H V C S Q T A Z, absolute and relative. */
final class SvgPathData {

    private static final Pattern TOKEN = Pattern.compile("[MmLlHhVvCcSsQqTtAaZz]|[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?");

    private SvgPathData() {
    }

    /** Appends the path to {@code cs} in the path's own coordinates (the caller sets the transform). */
    static void append(PDPageContentStream cs, String data) throws IOException {
        List<String> tokens = new ArrayList<>();
        Matcher m = TOKEN.matcher(data);
        while (m.find()) {
            tokens.add(m.group());
        }
        int i = 0;
        char command = 0;
        double x = 0;
        double y = 0;
        double startX = 0;
        double startY = 0;
        double lastCx = 0;
        double lastCy = 0;
        char previous = 0;
        while (i < tokens.size()) {
            String token = tokens.get(i);
            if (Character.isLetter(token.charAt(0))) {
                command = token.charAt(0);
                i++;
                if (command == 'Z' || command == 'z') {
                    cs.closePath();
                    x = startX;
                    y = startY;
                    previous = command;
                    continue;
                }
            }
            boolean rel = Character.isLowerCase(command);
            switch (Character.toUpperCase(command)) {
                case 'M' -> {
                    double nx = num(tokens, i) + (rel ? x : 0);
                    double ny = num(tokens, i + 1) + (rel ? y : 0);
                    i += 2;
                    cs.moveTo((float) nx, (float) ny);
                    x = nx;
                    y = ny;
                    startX = nx;
                    startY = ny;
                    // further pairs are implicit line-tos
                    command = rel ? 'l' : 'L';
                }
                case 'L' -> {
                    x = num(tokens, i) + (rel ? x : 0);
                    y = num(tokens, i + 1) + (rel ? y : 0);
                    i += 2;
                    cs.lineTo((float) x, (float) y);
                }
                case 'H' -> {
                    x = num(tokens, i) + (rel ? x : 0);
                    i++;
                    cs.lineTo((float) x, (float) y);
                }
                case 'V' -> {
                    y = num(tokens, i) + (rel ? y : 0);
                    i++;
                    cs.lineTo((float) x, (float) y);
                }
                case 'C' -> {
                    double x1 = num(tokens, i) + (rel ? x : 0);
                    double y1 = num(tokens, i + 1) + (rel ? y : 0);
                    double x2 = num(tokens, i + 2) + (rel ? x : 0);
                    double y2 = num(tokens, i + 3) + (rel ? y : 0);
                    double nx = num(tokens, i + 4) + (rel ? x : 0);
                    double ny = num(tokens, i + 5) + (rel ? y : 0);
                    i += 6;
                    cs.curveTo((float) x1, (float) y1, (float) x2, (float) y2, (float) nx, (float) ny);
                    lastCx = x2;
                    lastCy = y2;
                    x = nx;
                    y = ny;
                }
                case 'S' -> {
                    boolean afterCurve = previous == 'C' || previous == 'c' || previous == 'S' || previous == 's';
                    double x1 = afterCurve ? 2 * x - lastCx : x;
                    double y1 = afterCurve ? 2 * y - lastCy : y;
                    double x2 = num(tokens, i) + (rel ? x : 0);
                    double y2 = num(tokens, i + 1) + (rel ? y : 0);
                    double nx = num(tokens, i + 2) + (rel ? x : 0);
                    double ny = num(tokens, i + 3) + (rel ? y : 0);
                    i += 4;
                    cs.curveTo((float) x1, (float) y1, (float) x2, (float) y2, (float) nx, (float) ny);
                    lastCx = x2;
                    lastCy = y2;
                    x = nx;
                    y = ny;
                }
                case 'Q' -> {
                    double qx = num(tokens, i) + (rel ? x : 0);
                    double qy = num(tokens, i + 1) + (rel ? y : 0);
                    double nx = num(tokens, i + 2) + (rel ? x : 0);
                    double ny = num(tokens, i + 3) + (rel ? y : 0);
                    i += 4;
                    quad(cs, x, y, qx, qy, nx, ny);
                    lastCx = qx;
                    lastCy = qy;
                    x = nx;
                    y = ny;
                }
                case 'T' -> {
                    boolean afterQuad = previous == 'Q' || previous == 'q' || previous == 'T' || previous == 't';
                    double qx = afterQuad ? 2 * x - lastCx : x;
                    double qy = afterQuad ? 2 * y - lastCy : y;
                    double nx = num(tokens, i) + (rel ? x : 0);
                    double ny = num(tokens, i + 1) + (rel ? y : 0);
                    i += 2;
                    quad(cs, x, y, qx, qy, nx, ny);
                    lastCx = qx;
                    lastCy = qy;
                    x = nx;
                    y = ny;
                }
                case 'A' -> {
                    double rx = num(tokens, i);
                    double ry = num(tokens, i + 1);
                    // i + 2 is the x-axis rotation: the icon arcs are not rotated
                    boolean large = num(tokens, i + 3) != 0;
                    boolean sweep = num(tokens, i + 4) != 0;
                    double nx = num(tokens, i + 5) + (rel ? x : 0);
                    double ny = num(tokens, i + 6) + (rel ? y : 0);
                    i += 7;
                    arc(cs, x, y, rx, ry, large, sweep, nx, ny);
                    x = nx;
                    y = ny;
                }
                default -> throw new IOException("Unsupported path command " + command);
            }
            previous = command;
        }
    }

    private static double num(List<String> tokens, int index) throws IOException {
        if (index >= tokens.size() || Character.isLetter(tokens.get(index).charAt(0))) {
            throw new IOException("Malformed path data");
        }
        return Double.parseDouble(tokens.get(index));
    }

    private static void quad(PDPageContentStream cs, double x0, double y0, double qx, double qy, double x, double y)
            throws IOException {
        cs.curveTo((float) (x0 + 2.0 / 3 * (qx - x0)), (float) (y0 + 2.0 / 3 * (qy - y0)),
                (float) (x + 2.0 / 3 * (qx - x)), (float) (y + 2.0 / 3 * (qy - y)), (float) x, (float) y);
    }

    /**
     * An elliptical arc (axes parallel to the coordinate axes) from the current point as cubic Bezier segments.
     * {@code sweep} = the positive angle direction of the path's coordinate system (SVG sweep flag 1).
     */
    static void arc(PDPageContentStream cs, double x0, double y0, double rxIn, double ryIn, boolean large,
                    boolean sweep, double x, double y) throws IOException {
        double rx = Math.abs(rxIn);
        double ry = Math.abs(ryIn);
        if ((x0 == x && y0 == y) || rx == 0 || ry == 0) {
            cs.lineTo((float) x, (float) y);
            return;
        }
        double hx = (x0 - x) / 2;
        double hy = (y0 - y) / 2;
        double lambda = hx * hx / (rx * rx) + hy * hy / (ry * ry);
        if (lambda > 1) {
            double scale = Math.sqrt(lambda);
            rx *= scale;
            ry *= scale;
        }
        double numerator = rx * rx * ry * ry - rx * rx * hy * hy - ry * ry * hx * hx;
        double denominator = rx * rx * hy * hy + ry * ry * hx * hx;
        double coefficient = Math.sqrt(Math.max(0, numerator / denominator)) * (large == sweep ? -1 : 1);
        double cxp = coefficient * rx * hy / ry;
        double cyp = -coefficient * ry * hx / rx;
        double cx = cxp + (x0 + x) / 2;
        double cy = cyp + (y0 + y) / 2;
        double start = Math.atan2((hy - cyp) / ry, (hx - cxp) / rx);
        double end = Math.atan2((-hy - cyp) / ry, (-hx - cxp) / rx);
        double delta = end - start;
        if (!sweep && delta > 0) {
            delta -= 2 * Math.PI;
        } else if (sweep && delta < 0) {
            delta += 2 * Math.PI;
        }
        int segments = (int) Math.ceil(Math.abs(delta) / (Math.PI / 2) - 1e-9);
        double step = delta / segments;
        double k = 4.0 / 3 * Math.tan(step / 4);
        double a = start;
        for (int s = 0; s < segments; s++) {
            double b = a + step;
            double c1x = cx + rx * (Math.cos(a) - k * Math.sin(a));
            double c1y = cy + ry * (Math.sin(a) + k * Math.cos(a));
            double c2x = cx + rx * (Math.cos(b) + k * Math.sin(b));
            double c2y = cy + ry * (Math.sin(b) - k * Math.cos(b));
            double ex = s == segments - 1 ? x : cx + rx * Math.cos(b);
            double ey = s == segments - 1 ? y : cy + ry * Math.sin(b);
            cs.curveTo((float) c1x, (float) c1y, (float) c2x, (float) c2y, (float) ex, (float) ey);
            a = b;
        }
    }
}
