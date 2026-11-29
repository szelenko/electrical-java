package app.electrical.core.pdf;

import app.electrical.core.model.PanelContent;
import app.electrical.core.shortcircuit.ShortCircuit;
import app.electrical.core.summary.PanelSummary;
import app.electrical.core.summary.Translate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The content table («Таблиця вмісту») of a panel as plain localised text: the {@link PanelSummary} flattened to rows
 * the way the web export ({@code pdfExport.ts}, {@code itemRows} / {@code sectionRows}) sends it. Cells are cut to
 * {@value #MAX_CELL_CHARS} characters, a row holds at most {@value #MAX_CELLS_PER_ROW} cells.
 */
public final class ContentTable {

    /** A section: a heading and its rows (each row is a list of cells). */
    public record Section(String heading, List<List<String>> rows) {
        public Section {
            rows = rows.stream().<List<String>>map(List::copyOf).toList();
        }
    }

    /** The whole table. */
    public record Table(String title, List<Section> sections) {
        public Table {
            sections = List.copyOf(sections);
        }
    }

    /** Longest cell, in code points (the web limit). */
    public static final int MAX_CELL_CHARS = 500;
    /** Most cells in a row (the web limit); more cells continue in the next row. */
    public static final int MAX_CELLS_PER_ROW = 10;

    private static final String SUB_ITEM_PREFIX = "– ";
    private static final String ELLIPSIS = "…";

    private ContentTable() {
    }

    /** @param title the table title (the web uses «Таблиця вмісту») */
    public static Table build(PanelContent content, List<ShortCircuit> shortCircuits, Translate t, String title) {
        List<Section> sections = PanelSummary.build(content, shortCircuits, t).stream()
                .map(section -> new Section(section.heading(), sectionRows(section))).toList();
        return new Table(title, sections);
    }

    private static List<List<String>> sectionRows(PanelSummary.Section section) {
        List<List<String>> rows = new ArrayList<>();
        section.notes().forEach(note -> rows.add(List.of(clip(note))));
        section.alert().ifPresent(alert -> rows.add(List.of(clip(alert))));
        if (section.items().isEmpty()) {
            section.empty().ifPresent(empty -> rows.add(List.of(clip(empty))));
        }
        for (PanelSummary.Item item : section.items()) {
            rows.addAll(itemRows(item));
        }
        return rows;
    }

    /** The item's text with its headingless sub-list in the same row(s), then every headed group below. */
    private static List<List<String>> itemRows(PanelSummary.Item item) {
        List<String> cells = new ArrayList<>();
        cells.add(item.text());
        item.groups().stream().filter(g -> g.heading().isEmpty())
                .forEach(g -> g.items().forEach(sub -> cells.add(sub.text())));
        List<List<String>> rows = new ArrayList<>();
        for (int from = 0; from < cells.size(); from += MAX_CELLS_PER_ROW) {
            rows.add(cells.subList(from, Math.min(from + MAX_CELLS_PER_ROW, cells.size())).stream()
                    .map(ContentTable::clip).toList());
        }
        for (PanelSummary.Group group : item.groups()) {
            Optional<String> heading = group.heading();
            if (heading.isEmpty()) {
                continue;
            }
            rows.add(List.of(clip(heading.get())));
            if (group.items().isEmpty()) {
                group.empty().ifPresent(empty -> rows.add(List.of(clip(SUB_ITEM_PREFIX + empty))));
            }
            group.items().forEach(sub -> rows.add(List.of(clip(SUB_ITEM_PREFIX + sub.text()))));
        }
        return rows;
    }

    /** At most {@value #MAX_CELL_CHARS} code points, with «…» when cut. */
    static String clip(String text) {
        if (text.codePointCount(0, text.length()) <= MAX_CELL_CHARS) {
            return text;
        }
        return text.substring(0, text.offsetByCodePoints(0, MAX_CELL_CHARS - 1)) + ELLIPSIS;
    }
}
