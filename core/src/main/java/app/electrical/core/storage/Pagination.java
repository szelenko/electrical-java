package app.electrical.core.storage;

import java.util.List;

/** Page arithmetic of the panel lists (pages are 1-based; there is always at least one page). */
public final class Pagination {

    private Pagination() {
    }

    public static int pageCount(int totalItems, int pageSize) {
        return Math.max(1, (totalItems + pageSize - 1) / pageSize);
    }

    /** The items of {@code page}, clamped to the last page when it is past the end. */
    public static <T> List<T> slice(List<T> items, int page, int pageSize) {
        int clamped = clamp(page, items.size(), pageSize);
        int from = Math.min(items.size(), (clamped - 1) * pageSize);
        return items.subList(from, Math.min(items.size(), from + pageSize));
    }

    /** {@code page} limited to {@code 1..pageCount}. */
    public static int clamp(int page, int totalItems, int pageSize) {
        return Math.max(1, Math.min(page, pageCount(totalItems, pageSize)));
    }
}
