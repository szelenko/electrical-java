package app.electrical.core.storage;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Imports several panel files and zip bundles in one go. Every panel is imported on its own with
 * {@link PanelStore#importPanel}, so one failure never stops the others, and panels imported earlier in the
 * batch count for the name-suffix rule. A violated archive limit fails that archive only (one failed item).
 */
public final class PanelImporter {

    private static final String ZIP = ".zip";

    private PanelImporter() {
    }

    public static List<ImportItem> importAll(PanelStore store, List<Path> files, String conflictSuffix) {
        List<ImportItem> items = new ArrayList<>();
        for (Path file : files) {
            String name = file.getFileName().toString();
            if (name.toLowerCase(Locale.ROOT).endsWith(ZIP)) {
                importArchive(store, file, name, conflictSuffix, items);
            } else {
                items.add(importOne(name, () -> store.importPanel(file, conflictSuffix)));
            }
        }
        return items;
    }

    private static void importArchive(PanelStore store, Path file, String name, String conflictSuffix,
                                      List<ImportItem> items) {
        List<ImportItem> fromArchive = new ArrayList<>();
        try {
            PanelBundle.forEachPanelFile(file, (entry, bytes) ->
                    fromArchive.add(importOne(entry, () -> store.importPanel(bytes, conflictSuffix))));
        } catch (BundleException e) {
            // the limits are checked before the first entry is handed out; keep whatever was imported anyway
            items.addAll(fromArchive);
            items.add(ImportItem.failed(name, e));
            return;
        }
        if (fromArchive.isEmpty()) {
            items.add(ImportItem.failed(name, new BundleException(BundleException.Reason.EMPTY_ARCHIVE,
                    "The archive holds no panel files.", null)));
        }
        items.addAll(fromArchive);
    }

    private interface Import {
        app.electrical.core.model.StoredPanel run() throws PanelStoreException;
    }

    private static ImportItem importOne(String source, Import action) {
        try {
            return ImportItem.success(source, action.run());
        } catch (PanelStoreException | RuntimeException e) {
            // an unexpected failure of one entry is that entry's failure, never the archive's
            return ImportItem.failed(source, e);
        }
    }
}
