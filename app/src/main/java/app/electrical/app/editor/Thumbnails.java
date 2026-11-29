package app.electrical.app.editor;

import app.electrical.app.i18n.Messages;
import app.electrical.core.editor.Creation;
import app.electrical.core.geometry.BlockBox;
import app.electrical.core.geometry.BusbarBox;
import app.electrical.core.geometry.Drawing;
import app.electrical.core.geometry.ElementBox;
import app.electrical.core.geometry.Geometry;
import app.electrical.core.geometry.Layout;
import app.electrical.core.geometry.Part;
import app.electrical.core.geometry.SchematicArt;
import app.electrical.core.geometry.SchematicPalette;
import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Element;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Phases;
import app.electrical.core.model.Rail;
import app.electrical.core.model.TerminalBlock;
import java.util.List;
import java.util.Set;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;

/** Small static pictures of what an add-element card creates, drawn with the editor's own art (the web {@code AddElementThumb}). */
final class Thumbnails {

    static final double WIDTH = 132;
    static final double HEIGHT = 100;
    private static final int GAP = 20;
    private static final int FRAME_H = Geometry.ELEMENT_H + Geometry.BUSBAR_H;

    private final Messages messages;
    private final SchematicPalette palette;

    Thumbnails(Messages messages, SchematicPalette palette) {
        this.messages = messages;
        this.palette = palette;
    }

    Node device(DeviceStyle style, Phases mode) {
        return element(Creation.newDevice(style, "thumb", 0, mode), mode);
    }

    Node accessory(AccessoryType type, Phases mode) {
        return element(Creation.newAccessory(type, "thumb", 0, mode), mode);
    }

    Node ats(Phases mode) {
        return element(Creation.newAts("thumb", 0, mode), mode);
    }

    Node railBlock() {
        TerminalBlock block = Creation.newRailBlock("thumb", 0);
        Rail rail = new Rail("thumb-rail", Geometry.ELEMENT_H, List.of(), List.of(block), List.of());
        return render(content(rail, List.of()), Phases.ONE);
    }

    Node rowBlock() {
        return render(content(new Rail("thumb-rail", Geometry.ELEMENT_H, List.of(), List.of(), List.of()),
                List.of(Creation.newRowBlock("thumb", 0))), Phases.ONE);
    }

    /** Two breakers with the bar lying against their input edge. */
    Node busbar(BusbarType type) {
        Element a = Creation.newDevice(DeviceStyle.BREAKER, "thumb-a", 0, Phases.ONE);
        Element b = Creation.newDevice(DeviceStyle.BREAKER, "thumb-b", 1, Phases.ONE);
        Rail rail = new Rail("thumb-rail", Geometry.ELEMENT_H, List.of(a, b), List.of(),
                List.of(new Busbar("thumb-bar", type, ItemColour.DEFAULT, "thumb-a", 2)));
        return render(content(rail, List.of()), Phases.ONE);
    }

    private Node element(Element element, Phases mode) {
        Rail rail = new Rail("thumb-rail", Geometry.ELEMENT_H, List.of(element), List.of(), List.of());
        return render(content(rail, List.of()), mode);
    }

    private static PanelContent content(Rail rail, List<TerminalBlock> topRow) {
        return new PanelContent(60, CableSide.TOP, CableSide.BOTTOM,
                List.of(Creation.newInputCable("thumb-cable", "thumb-w1", "thumb-w2")), List.of(), topRow, List.of(),
                List.of(rail), List.of());
    }

    private Node render(PanelContent content, Phases mode) {
        Drawing drawing = SchematicArt.of(content, DrawingCaptions.of(messages), Set.of(), palette);
        Layout layout = drawing.layout();
        Group art = new Group();
        for (Part part : drawing.parts()) {
            switch (part.kind()) {
                case ELEMENT, RAIL_BLOCK, ROW_BLOCK, BUSBAR, ELEMENT_CONTACTS, BLOCK_CONTACTS, BUSBAR_FEEDS ->
                        art.getChildren().add(PartNodes.of(part));
                default -> { }
            }
        }
        double x = Double.MAX_VALUE;
        double y = Double.MAX_VALUE;
        double right = 0;
        double bottom = 0;
        for (ElementBox b : layout.elements().values()) {
            x = Math.min(x, b.x());
            y = Math.min(y, b.y());
            right = Math.max(right, b.x() + b.w());
            bottom = Math.max(bottom, b.y() + b.h());
        }
        for (BlockBox b : layout.blocks().values()) {
            x = Math.min(x, b.x());
            y = Math.min(y, b.y());
            right = Math.max(right, b.x() + b.w());
            bottom = Math.max(bottom, b.y() + b.h());
        }
        for (BusbarBox b : layout.busbars().values()) {
            y = Math.min(y, b.y());
            bottom = Math.max(bottom, b.y() + b.h());
        }
        // one frame for every card keeps the scale true: the widest picture is 3 modules (4 in the 3-phase mode)
        double frameW = (mode == Phases.THREE ? 4 : 3) * Geometry.MODULE + 2.0 * GAP;
        double frameH = FRAME_H + 2.0 * GAP;
        double scale = Math.min(WIDTH / frameW, HEIGHT / frameH);
        double w = right - x;
        double h = bottom - y;
        art.getTransforms().setAll(new Translate((WIDTH - w * scale) / 2 - x * scale,
                (HEIGHT - h * scale) / 2 - y * scale), new Scale(scale, scale));
        Group holder = new Group(art);
        Pane pane = new Pane(holder);
        pane.setPrefSize(WIDTH, HEIGHT);
        pane.setMinSize(WIDTH, HEIGHT);
        pane.setMaxSize(WIDTH, HEIGHT);
        pane.setClip(new Rectangle(WIDTH, HEIGHT));
        pane.setMouseTransparent(true);
        return pane;
    }
}
