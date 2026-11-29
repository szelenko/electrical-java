package app.electrical.core.editor;

import java.util.UUID;

/** Source of new item ids; injectable so tests can be deterministic. */
@FunctionalInterface
public interface IdSupplier {

    String next();

    /** Random lowercase UUIDs (version 4). */
    static IdSupplier random() {
        return () -> UUID.randomUUID().toString();
    }
}
