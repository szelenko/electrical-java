package app.electrical.core.storage;

import java.nio.file.Path;

/** Test helper: a separate JVM that opens the store, reports it and holds the lock until stdin closes. */
public final class LockHolderMain {

    private LockHolderMain() {
    }

    public static void main(String[] args) throws Exception {
        try (PanelStore ignored = PanelStore.open(Path.of(args[0]))) {
            System.out.println("locked");
            System.out.flush();
            System.in.readAllBytes();
        }
    }
}
