package app.electrical.app.editor;

import app.electrical.core.geometry.Colours;
import app.electrical.core.geometry.Drawing;
import app.electrical.core.geometry.Part;
import app.electrical.core.geometry.PathCommand;
import app.electrical.core.geometry.Primitive;
import app.electrical.core.geometry.Style;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javafx.geometry.VPos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Region;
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

/**
 * Read-only schematic of a panel: the core's {@link Drawing} turned into JavaFX shapes in model units (tenths of a
 * millimetre) and scaled to fit the available space. Knows no domain rule; zoom/pan and interaction come later.
 */
public final class SchematicView extends Region {

    private static final double PADDING = 8;
    private static final Color CANVAS = Color.web(Colours.CANVAS);
    /** The view takes whatever space it is given; its content scales to fit. */
    private static final double PREF_SIZE = 100;

    private final Group content = new Group();
    private final Translate translate = new Translate();
    private final Scale scale = new Scale(1, 1, 0, 0);
    private Drawing drawing;

    public SchematicView() {
        getStyleClass().add("schematic-view");
        setBackground(new Background(new BackgroundFill(CANVAS, null, null)));
        content.getTransforms().setAll(translate, scale);
        getChildren().add(content);
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);
        setMinSize(100, 100);
    }

    /**
     * Replaces the drawing shown.
     *
     * @param tooltips hover texts of cable boxes by cable id
     */
    public void setDrawing(Drawing newDrawing, Map<String, String> tooltips) {
        drawing = newDrawing;
        content.getChildren().setAll(build(newDrawing, tooltips));
        requestLayout();
    }

    @Override
    protected double computePrefWidth(double height) {
        return PREF_SIZE;
    }

    @Override
    protected double computePrefHeight(double width) {
        return PREF_SIZE;
    }

    @Override
    protected void layoutChildren() {
        if (drawing == null) {
            return;
        }
        var b = drawing.bounds();
        double availW = Math.max(1, getWidth() - 2 * PADDING);
        double availH = Math.max(1, getHeight() - 2 * PADDING);
        double s = Math.min(availW / Math.max(1, b.w()), availH / Math.max(1, b.h()));
        scale.setX(s);
        scale.setY(s);
        translate.setX(PADDING + (availW - b.w() * s) / 2 - b.x() * s);
        translate.setY(PADDING + (availH - b.h() * s) / 2 - b.y() * s);
    }

    private static List<Node> build(Drawing drawing, Map<String, String> tooltips) {
        List<Node> nodes = new ArrayList<>();
        for (Part part : drawing.parts()) {
            Group group = new Group();
            String kind = part.kind().name().toLowerCase(Locale.ROOT).replace('_', '-');
            group.getStyleClass().addAll("schematic-part", kind);
            group.setId(kind + "-" + part.id());
            for (Primitive primitive : part.primitives()) {
                group.getChildren().add(node(primitive));
            }
            String tooltip = part.kind() == Part.Kind.CABLE_BOX ? tooltips.get(part.id()) : null;
            if (tooltip != null) {
                // the shapes are mouse-transparent: the group must be hit on its bounds to show the tooltip
                group.setPickOnBounds(true);
                Tooltip.install(group, new Tooltip(tooltip));
            }
            nodes.add(group);
        }
        return nodes;
    }

    private static Node node(Primitive primitive) {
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
            case Primitive.Path p -> {
                Path shape = new Path();
                for (PathCommand command : p.commands()) {
                    switch (command) {
                        case PathCommand.MoveTo m -> shape.getElements().add(new MoveTo(m.x(), m.y()));
                        case PathCommand.LineTo l -> shape.getElements().add(new LineTo(l.x(), l.y()));
                        case PathCommand.ArcTo a -> {
                            ArcTo arc = new ArcTo(a.r(), a.r(), 0, a.x(), a.y(), false, a.sweep());
                            shape.getElements().add(arc);
                        }
                    }
                }
                yield paint(shape, p.style());
            }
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
