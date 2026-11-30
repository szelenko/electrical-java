package app.electrical.core.storage;

import app.electrical.core.model.StoredPanel;
import java.util.Optional;

/**
 * The outcome of importing one panel file: {@code source} is the file name (for an entry of a zip, its base
 * name; for a refused archive, the archive name); exactly one of {@code imported} and {@code failure} is present
 * ({@code failure} is a {@link PanelStoreException} or a {@link BundleException}).
 */
public record ImportItem(String source, Optional<StoredPanel> imported, Optional<Exception> failure) {

    static ImportItem success(String source, StoredPanel panel) {
        return new ImportItem(source, Optional.of(panel), Optional.empty());
    }

    static ImportItem failed(String source, Exception failure) {
        return new ImportItem(source, Optional.empty(), Optional.of(failure));
    }
}
