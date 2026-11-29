package app.electrical.core.editor;

import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarCoverage;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.Device;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.validation.Violation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Busbar problems found live (the web {@code busbarIssues}), derived from the validator's violations so the rules have
 * one home, and the non-blocking unjoined-neutral warning of an {@code L3} busbar.
 */
public final class BusbarIssues {

    /** The kind of a problem; {@link #key()} is the suffix of the message {@code editor.busbarIssue.<key>}. */
    public enum Kind {
        COUNT("count"), ANCHOR_MISSING("anchorMissing"), ANCHOR_ATS("anchorAts"), ANCHOR_COIL("anchorCoil"),
        TOO_FEW("tooFew"), NOT_DEVICE("notDevice"), GAP("gap"), COIL_DEVICE("coilDevice"), MIXED_SWAP("mixedSwap"),
        OVERLAP("overlap");

        private final String key;

        Kind(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }
    }

    private static final Pattern BUSBAR_PATH = Pattern.compile("content\\.rails\\[(\\d+)]\\.busbars\\[(\\d+)]");

    private BusbarIssues() {
    }

    /** Issues by busbar id (only busbars with a problem). */
    public static Map<String, List<Kind>> of(PanelContent content, List<Violation> violations) {
        Map<String, List<Kind>> out = new HashMap<>();
        for (Violation v : violations) {
            Matcher m = BUSBAR_PATH.matcher(v.path());
            Kind kind = kindOf(v.code());
            if (kind == null || !m.find()) {
                continue;
            }
            int rail = Integer.parseInt(m.group(1));
            int bar = Integer.parseInt(m.group(2));
            if (rail < content.rails().size() && bar < content.rails().get(rail).busbars().size()) {
                out.computeIfAbsent(content.rails().get(rail).busbars().get(bar).id(), k -> new ArrayList<>())
                        .add(kind);
            }
        }
        return out;
    }

    private static Kind kindOf(String code) {
        return switch (code) {
            case "value.out_of_range" -> Kind.COUNT;
            case "busbar.anchor_missing" -> Kind.ANCHOR_MISSING;
            case "busbar.anchor_not_device" -> Kind.ANCHOR_ATS;
            case "busbar.anchor_has_coil" -> Kind.ANCHOR_COIL;
            case "busbar.too_few" -> Kind.TOO_FEW;
            case "busbar.foreign_item" -> Kind.NOT_DEVICE;
            case "busbar.gap" -> Kind.GAP;
            case "busbar.coil_device" -> Kind.COIL_DEVICE;
            case "busbar.mixed_sides" -> Kind.MIXED_SWAP;
            case "busbar.already_covered" -> Kind.OVERLAP;
            default -> null;
        };
    }

    /** Devices whose N pole stays unjoined on an {@code L3} busbar (a warning, not a violation). */
    public static int unjoinedNeutrals(Rail rail, Busbar busbar) {
        if (busbar.type() != BusbarType.L3) {
            return 0;
        }
        BusbarCoverage.Result cover = BusbarCoverage.walk(BusbarCoverage.railItems(rail), busbar);
        int n = 0;
        for (Device d : cover.devices()) {
            if (d.poles().size() == 2 || d.poles().size() == 4) {
                n++;
            }
        }
        return n;
    }
}
