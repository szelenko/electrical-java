package app.electrical.app.editor;

import app.electrical.app.i18n.Messages;
import app.electrical.core.geometry.ElementBox;
import app.electrical.core.model.Accessory;
import app.electrical.core.model.Ats;
import app.electrical.core.model.Device;
import app.electrical.core.model.Element;
import java.util.Optional;

/** The click zone that switches an element, per shape (mirrors the control positions the shapes draw). */
final class ToggleZones {

    /** A zone in model units with its accessible label. */
    record Zone(double x, double y, double w, double h, String label) {
    }

    private ToggleZones() {
    }

    /** The zone of an element; an accessory has no on/off state and so no zone. */
    static Optional<Zone> of(Element element, ElementBox box, Messages m) {
        double cx = box.x() + box.w() / 2.0;
        if (element instanceof Accessory) {
            return Optional.empty();
        }
        if (element instanceof Ats ats) {
            double r = Math.min(80, box.w() / 5.0);
            double cy = box.y() + box.h() / 2.0;
            return Optional.of(new Zone(cx - r - 8, cy - r - 8, 2 * r + 16, 2 * r + 16, m.get("editor.toggle.ats",
                    "state", m.get("domain.ats.state." + ats.state().code()))));
        }
        Device device = (Device) element;
        String now = m.get(device.on() ? "domain.element.on" : "domain.element.off");
        double w = box.w();
        return Optional.of(switch (device.style()) {
            case RCD -> {
                double slot = Math.min(w * 0.4, 80);
                yield new Zone(cx - slot / 2 - 10, box.y() + 260, slot + 20, 260, m.get("editor.toggle.rcd", "state", now));
            }
            case RCBO -> {
                double slot = Math.min(w * 0.28, 70);
                yield new Zone(box.x() + w * 0.3 - slot / 2 - 10, box.y() + 260, slot + 20, 260,
                        m.get("editor.toggle.rcbo", "state", now));
            }
            case SWITCH -> {
                double slot = Math.min(w * 0.6, 220);
                yield new Zone(cx - slot / 2 - 10, box.y() + 290, slot + 20, 320,
                        m.get("editor.toggle.switch", "state", now));
            }
            case CONTACTOR -> {
                double win = Math.min(w * 0.6, 110);
                yield new Zone(cx - win / 2 - 10, box.y() + 270, win + 20, 110,
                        m.get("editor.toggle.contactor", "state", now));
            }
            case IMPULSE_RELAY -> {
                double r = Math.min(w * 0.28, 44);
                yield new Zone(cx - r - 10, box.y() + 360 - r - 10, 2 * r + 20, 2 * r + 20,
                        m.get("editor.toggle.impulseRelay", "state", now));
            }
            case VOLTAGE_RELAY -> new Zone(box.x() + 24, box.y() + 244, w - 48, 230,
                    m.get("editor.toggle.voltageRelay", "state", now));
            case BREAKER -> {
                double slot = Math.min(w * 0.45, 90);
                yield new Zone(cx - slot / 2 - 10, box.y() + 280, slot + 20, 320,
                        m.get("editor.toggle.breaker", "state", now));
            }
        });
    }
}
