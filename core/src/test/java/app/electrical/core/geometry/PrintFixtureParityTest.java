package app.electrical.core.geometry;

import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.PanelContent;
import app.electrical.core.pdf.PageGeometry;
import app.electrical.core.support.Fixtures;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The Java drawing against the reference render of the web editor ({@code shared/fixtures/print-schematic.svg},
 * produced by {@code frontend/src/editor/printSvg.ts} for {@code fullPrintPanel.ts}). Every rectangle, circle and
 * untransformed line of the reference must exist in the Java drawing of the same panel (the reference holds the extra
 * automatic wires only), and the wires with explicit bends must produce the same rounded paths.
 */
class PrintFixtureParityTest {

    private static String svg;
    private static Drawing drawing;
    private static List<Primitive> primitives;

    @BeforeAll
    static void load() throws IOException {
        svg = Files.readString(Fixtures.dir().resolve("print-schematic.svg"), StandardCharsets.UTF_8);
        PanelContent content = FullPrintPanel.content();
        drawing = SchematicArt.of(content, FullPrintPanel.UK, Set.of(), SchematicPalette.LIGHT);
        primitives = drawing.parts().stream().flatMap(p -> p.primitives().stream()).toList();
    }

    private static String num(double v) {
        String s = String.format(java.util.Locale.ROOT, "%.3f", v);
        s = s.contains(".") ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
        return s.equals("-0") ? "0" : s;
    }

    private static Pattern tag(String name) {
        return Pattern.compile("<" + name + " ([^>]*?)/?>");
    }

    private static String attr(String attrs, String name, String fallback) {
        Matcher m = Pattern.compile("(?<![\\w-])" + name + "=\"([^\"]*)\"").matcher(attrs);
        return m.find() ? m.group(1) : fallback;
    }

    private static List<String> reference(String name, java.util.function.Function<String, String> key) {
        return reference(svg, name, key);
    }

    private static List<String> reference(String source, String name, java.util.function.Function<String, String> key) {
        List<String> out = new ArrayList<>();
        Matcher m = tag(name).matcher(source);
        while (m.find()) {
            String key1 = key.apply(m.group(1));
            if (key1 != null) {
                out.add(key1);
            }
        }
        return out;
    }

    private static List<String> javaRectList() {
        List<String> out = new ArrayList<>();
        for (Primitive p : primitives) {
            if (p instanceof Primitive.Rect r) {
                out.add(num(r.x()) + "," + num(r.y()) + "," + num(r.w()) + "," + num(r.h()));
            }
        }
        return out;
    }

    private static Set<String> javaRects() {
        Set<String> out = new LinkedHashSet<>();
        for (Primitive p : primitives) {
            if (p instanceof Primitive.Rect r) {
                out.add(num(r.x()) + "," + num(r.y()) + "," + num(r.w()) + "," + num(r.h()));
            }
        }
        return out;
    }

    @Test
    void everyReferenceRectangleExistsInTheJavaDrawing() {
        List<String> expected = reference("rect", a -> num(Double.parseDouble(attr(a, "x", "0"))) + ","
                + num(Double.parseDouble(attr(a, "y", "0"))) + "," + num(Double.parseDouble(attr(a, "width", "0")))
                + "," + num(Double.parseDouble(attr(a, "height", "0"))));

        assertThat(expected).hasSizeGreaterThan(100);
        assertThat(javaRects()).isNotEmpty().containsAll(expected);
        assertThat(javaRectList()).as("rectangle count (Java vs reference)").hasSameSizeAs(expected);
        assertThat(expected).as("no reference rectangle is missing from Java and none is extra")
                .containsExactlyInAnyOrderElementsOf(javaRectList());
    }

    @Test
    void everyReferenceCircleExistsInTheJavaDrawing() {
        List<String> expected = reference("circle", a -> num(Double.parseDouble(attr(a, "cx", "0"))) + ","
                + num(Double.parseDouble(attr(a, "cy", "0"))) + "," + num(Double.parseDouble(attr(a, "r", "0"))));
        List<String> actual = new ArrayList<>();
        primitives.stream().filter(Primitive.Circle.class::isInstance).map(Primitive.Circle.class::cast)
                .forEach(c -> actual.add(num(c.cx()) + "," + num(c.cy()) + "," + num(c.r())));

        assertThat(expected).hasSizeGreaterThan(100);
        assertThat(actual).isNotEmpty().containsAll(expected);
        assertThat(actual).as("circle count (Java vs reference)").hasSameSizeAs(expected)
                .containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void everyUntransformedReferenceLineExistsInTheJavaDrawing() {
        // screw slots are drawn by the reference inside a rotate(30) group, by Java with pre-rotated end points
        String withoutScrews = svg.replaceAll("<g transform=\"rotate\\(30 [^\"]*\\)\">.*?</g>", "");
        List<String> expected = reference(withoutScrews, "line", a -> a.contains("transform=") ? null
                : num(Double.parseDouble(attr(a, "x1", "0"))) + "," + num(Double.parseDouble(attr(a, "y1", "0")))
                + "," + num(Double.parseDouble(attr(a, "x2", "0"))) + "," + num(Double.parseDouble(attr(a, "y2", "0"))));
        Set<String> actual = new LinkedHashSet<>();
        primitives.stream().filter(Primitive.Line.class::isInstance).map(Primitive.Line.class::cast)
                .forEach(l -> actual.add(num(l.x1()) + "," + num(l.y1()) + "," + num(l.x2()) + "," + num(l.y2())));

        assertThat(expected).isNotEmpty();
        assertThat(actual).isNotEmpty().containsAll(expected);
    }

    @Test
    void everyReferenceTextExistsInTheJavaDrawing() {
        Set<String> expected = new LinkedHashSet<>();
        Matcher m = Pattern.compile("<text [^>]*>([^<]*)</text>").matcher(svg);
        while (m.find()) {
            expected.add(m.group(1));
        }
        Set<String> actual = new LinkedHashSet<>();
        primitives.stream().filter(Primitive.Label.class::isInstance).map(Primitive.Label.class::cast)
                .forEach(l -> actual.add(l.text()));

        assertThat(expected).isNotEmpty();
        assertThat(actual).isNotEmpty().containsAll(expected);
        assertThat(expected).as("no Java label is missing from the reference").containsAll(actual);
    }

    @Test
    void theSheetAndTheViewBoxMatchTheReference() {
        Matcher m = Pattern.compile("viewBox=\"(-?[\\d.]+) (-?[\\d.]+) (-?[\\d.]+) (-?[\\d.]+)\"").matcher(svg);
        assertThat(m.find()).isTrue();
        PageGeometry.Size size = PageGeometry.drawingSize(drawing.bounds());

        assertThat(drawing.layout().width()).isEqualTo(7400);
        assertThat(drawing.layout().height()).isEqualTo(6800);
        assertThat(drawing.bounds().x() / 10.0 - PageGeometry.DRAWING_PAD_MM).isEqualTo(Double.parseDouble(m.group(1)));
        assertThat(drawing.bounds().y() / 10.0 - PageGeometry.DRAWING_PAD_MM).isEqualTo(Double.parseDouble(m.group(2)));
        assertThat(size.w()).isEqualTo(Double.parseDouble(m.group(3)));
        assertThat(size.h()).isEqualTo(Double.parseDouble(m.group(4)));
    }

    @Test
    void wiresWithExplicitBendsGetTheReferenceRoundedPaths() {
        List<String> referencePaths = reference("path", a -> attr(a, "d", ""));
        List<String> javaPaths = new ArrayList<>();
        for (Part part : drawing.parts()) {
            if (part.kind() == Part.Kind.WIRE) {
                for (Primitive p : part.primitives()) {
                    javaPaths.add(path(((Primitive.Path) p).commands()));
                }
            }
        }

        assertThat(javaPaths).hasSize(1 + 1 + 2 + 1);
        assertThat(referencePaths).containsAll(javaPaths);
    }

    @Test
    void aShortCircuitWireGetsAHaloUnderItsBaseStroke() {
        var layout = drawing.layout();
        var wire = FullPrintPanel.content().wires().get(3);
        Part part = SchematicArt.wirePart(layout, wire, true).orElseThrow();

        assertThat(part.primitives()).hasSize(2);
        assertThat(((Primitive.Path) part.primitives().get(0)).style().stroke()).isEqualTo("#ff00ff");
        assertThat(((Primitive.Path) part.primitives().get(0)).style().strokeOpacity()).isEqualTo(0.5);
        assertThat(((Primitive.Path) part.primitives().get(0)).style().strokeWidth()).isEqualTo(15 + 20);
        assertThat(((Primitive.Path) part.primitives().get(1)).style().stroke()).isEqualTo("#7b4a1e");
    }

    private static String path(List<PathCommand> commands) {
        StringBuilder sb = new StringBuilder();
        for (PathCommand c : commands) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            switch (c) {
                case PathCommand.MoveTo m -> sb.append('M').append(num(m.x())).append(' ').append(num(m.y()));
                case PathCommand.LineTo l -> sb.append('L').append(num(l.x())).append(' ').append(num(l.y()));
                case PathCommand.ArcTo a -> sb.append("A").append(num(a.r())).append(' ').append(num(a.r()))
                        .append(" 0 0 ").append(a.sweep() ? 1 : 0).append(' ').append(num(a.x())).append(' ')
                        .append(num(a.y()));
            }
        }
        return sb.toString();
    }
}
