package app.electrical.app.editor;

import app.electrical.core.geometry.Part;
import app.electrical.core.geometry.PathCommand;
import app.electrical.core.geometry.Primitive;
import app.electrical.core.geometry.Style;
import java.util.List;
import java.util.Locale;
import javafx.geometry.VPos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.ArcTo;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.Shape;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;

/** Turns the core's drawing {@link Part}s into JavaFX nodes in model units (tenths of a millimetre); all mouse-transparent. */
final class PartNodes {

    private PartNodes() {
    }

    /** The node of a part: a group of its primitives with style classes and an id. */
    static Group of(Part part) {
        Group group = new Group();
        String kind = part.kind().name().toLowerCase(Locale.ROOT).replace('_', '-');
        group.getStyleClass().addAll("schematic-part", kind);
        group.setId(kind + "-" + part.id());
        for (Primitive primitive : part.primitives()) {
            group.getChildren().add(node(primitive));
        }
        group.setMouseTransparent(true);
        return group;
    }

    /** The nodes of a list of primitives (for thumbnails). */
    static List<Node> nodes(List<Primitive> primitives) {
        return primitives.stream().map(PartNodes::node).toList();
    }

    /** A stroked, unfilled path of the commands. */
    static Path path(List<PathCommand> commands) {
        Path shape = new Path();
        for (PathCommand command : commands) {
            switch (command) {
                case PathCommand.MoveTo m -> shape.getElements().add(new MoveTo(m.x(), m.y()));
                case PathCommand.LineTo l -> shape.getElements().add(new LineTo(l.x(), l.y()));
                case PathCommand.ArcTo a -> shape.getElements().add(new ArcTo(a.r(), a.r(), 0, a.x(), a.y(), false, a.sweep()));
            }
        }
        shape.setFill(null);
        return shape;
    }

    static Node node(Primitive primitive) {
        return switch (primitive) {
            case Primitive.Rect r -> {
                Rectangle shape = new Rectangle(r.x(), r.y(), r.w(), r.h());
                shape.setArcWidth(2 * r.rx());
                shape.setArcHeight(2 * r.rx());
                yield paint(shape, r.style());
            }
            case Primitive.Circle c -> paint(new Circle(c.cx(), c.cy(), c.r()), c.style());
            case Primitive.Line l -> paint(new Line(l.x1(), l.y1(), l.x2(), l.y2()), l.style());
            case Primitive.Polygon p -> {
                Polygon shape = new Polygon();
                for (double[] point : p.points()) {
                    shape.getPoints().addAll(point[0], point[1]);
                }
                yield paint(shape, p.style());
            }
            case Primitive.Path p -> paint(path(p.commands()), p.style());
            case Primitive.Label l -> label(l);
            case Primitive.Icon i -> {
                SVGPath shape = new SVGPath();
                shape.setContent(i.path());
                shape.setFill(Color.web(i.fill()));
                shape.getTransforms().setAll(new Translate(i.cx(), i.cy()), new Rotate(i.rotation()),
                        new Scale(i.size() / 24, i.size() / 24), new Translate(-12, -12));
                yield shape;
            }
        };
    }

    private static Shape paint(Shape shape, Style style) {
        shape.setFill(style.hasFill() ? paintOf(style.fill(), style.fillOpacity()) : null);
        if (style.hasStroke()) {
            shape.setStroke(Color.web(style.stroke()));
            shape.setStrokeWidth(style.strokeWidth());
            if (!style.dash().isEmpty()) {
                shape.getStrokeDashArray().setAll(style.dash());
            }
            shape.setStrokeLineCap(style.roundCap() ? StrokeLineCap.ROUND : StrokeLineCap.BUTT);
            shape.setStrokeLineJoin(style.roundJoin() ? StrokeLineJoin.ROUND : StrokeLineJoin.MITER);
        } else {
            shape.setStroke(null);
        }
        shape.setMouseTransparent(true);
        return shape;
    }

    private static Paint paintOf(String colour, double opacity) {
        Color c = Color.web(colour);
        return opacity >= 1 ? c : new Color(c.getRed(), c.getGreen(), c.getBlue(), opacity);
    }

    private static Node label(Primitive.Label l) {
        Group group = new Group();
        if (l.haloWidth() > 0) {
            Text halo = text(l);
            halo.setFill(Color.web(l.haloColour()));
            halo.setStroke(Color.web(l.haloColour()));
            halo.setStrokeWidth(l.haloWidth());
            halo.setStrokeLineJoin(StrokeLineJoin.ROUND);
            group.getChildren().add(halo);
        }
        group.getChildren().add(text(l));
        group.setMouseTransparent(true);
        if (l.rotation() != 0) {
            group.getTransforms().add(new Rotate(l.rotation(), l.x(), l.y()));
        }
        return group;
    }

    private static Text text(Primitive.Label l) {
        Text t = new Text(l.text());
        t.setFont(Font.font(null, l.weight() >= 700 ? FontWeight.BOLD : l.weight() >= 600 ? FontWeight.SEMI_BOLD
                : FontWeight.NORMAL, l.size()));
        t.setFill(Color.web(l.fill()));
        t.setTextOrigin(l.centred() ? VPos.CENTER : VPos.BASELINE);
        double width = t.getLayoutBounds().getWidth();
        // Deviation from the web editor: the text is compressed only when it is measured wider than its target
        // width and is never stretched to it (SVG textLength would also stretch a narrower text).
        double squeeze = l.fitWidth() > 0 && width > l.fitWidth() ? l.fitWidth() / width : 1;
        double shown = width * squeeze;
        double left = switch (l.anchor()) {
            case START -> l.x();
            case MIDDLE -> l.x() - shown / 2;
            case END -> l.x() - shown;
        };
        t.setX(left);
        t.setY(l.y());
        if (squeeze < 1) {
            t.getTransforms().add(new Scale(squeeze, 1, left, l.y()));
        }
        return t;
    }
}
