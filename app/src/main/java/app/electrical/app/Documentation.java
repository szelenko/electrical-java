package app.electrical.app;

import app.electrical.app.i18n.Messages;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.Locale;
import java.util.stream.Stream;
import javafx.application.HostServices;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

/**
 * The offline documentation (the MkDocs site built for {@code file://}), opened in the system browser. It is the
 * {@code docs} folder of the runtime ({@code java.home/docs}, put there by the packaging); the system property
 * {@value #DIRECTORY_PROPERTY} points elsewhere for development. The default language (uk) is at the root of the
 * site, every other language in a folder named after it.
 *
 * <p>On Linux the browser is often a snap or flatpak that cannot read the install folder or the temporary mount of an
 * AppImage (which is gone after the application exits), so there the documentation is first copied to
 * {@code ~/Electrical/docs/<version>/} (also when the source is the development property, so that it behaves alike) and
 * opened from the copy. The copy is made once per version and build: it is written to a temporary folder and renamed, a
 * marker file records what it was copied from, and the folders of other versions are removed. Windows and macOS open
 * the files in place.
 */
final class Documentation {

    static final String DIRECTORY_PROPERTY = "electrical.docs.dir";

    private static final String MARKER = ".copied-from";
    private static final String TEMP_PREFIX = ".copy-";

    private final HostServices host;
    private final Background background;

    Documentation(HostServices host, Background background) {
        this.host = host;
        this.background = background;
    }

    /** Opens a web address in the system browser. */
    void openLink(String url) {
        host.showDocument(url);
    }

    /** The documentation folder: the system property if set, otherwise the one of the runtime (it may not exist). */
    static Path directory() {
        String configured = System.getProperty(DIRECTORY_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured);
        }
        return Path.of(System.getProperty("java.home")).resolve("docs");
    }

    /** The start page of {@code language} in {@code directory}. */
    static Path indexFile(Path directory, Locale language) {
        return Messages.UK.getLanguage().equals(language.getLanguage())
                ? directory.resolve("index.html")
                : directory.resolve(language.getLanguage()).resolve("index.html");
    }

    /** Where the Linux copy of this version lives: {@code ~/Electrical/docs/<version>}. */
    static Path copyDirectory(String version) {
        String name = version.isBlank() ? "unknown" : version.replaceAll("[^A-Za-z0-9._+-]", "_");
        return Path.of(System.getProperty("user.home"), "Electrical", "docs", name);
    }

    private static boolean linux() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("linux");
    }

    /** Opens the start page of the current language in the browser; a notice with the path if that is not possible. */
    void open(Messages messages, Window owner) {
        Path source = directory().toAbsolutePath();
        Locale language = messages.locale();
        Path index = indexFile(source, language);
        if (!Files.isRegularFile(index)) {
            notify(messages, owner, messages.get("help.notFound", "path", index.toString()));
            return;
        }
        if (!linux()) {
            show(messages, owner, index);
            return;
        }
        Path target = copyDirectory(AppVersion.load().version());
        background.run(() -> {
            ensureCopy(source, target, fingerprint(index));
            return indexFile(target, language);
        }, copied -> show(messages, owner, copied),
                failure -> notify(messages, owner, messages.get("help.copyFailed", "path", target.toString())));
    }

    private void show(Messages messages, Window owner, Path index) {
        try {
            // ASCII form: a path with non-ASCII characters (a Windows user name) must survive the URI
            host.showDocument(index.toUri().toASCIIString());
        } catch (RuntimeException e) {
            notify(messages, owner, messages.get("help.openFailed", "path", index.toString()));
        }
    }

    /** What the copy was made from: the app version and the time of the source start page (changes with a new build). */
    private static String fingerprint(Path index) throws IOException {
        return AppVersion.load().version() + ":" + Files.getLastModifiedTime(index).toMillis();
    }

    /** Makes {@code target} a complete copy of {@code source} (unless it already is) and removes the other version folders. */
    static void ensureCopy(Path source, Path target, String fingerprint) throws IOException {
        Path root = target.getParent();
        if (!fingerprint.equals(marker(target))) {
            Files.createDirectories(root);
            Path temp = Files.createTempDirectory(root, TEMP_PREFIX);
            try {
                copyTree(source, temp);
                Files.writeString(temp.resolve(MARKER), fingerprint, StandardCharsets.UTF_8);
                if (Files.exists(target)) {
                    // an incomplete or outdated copy is moved aside first, so the rename of the new one is atomic
                    Files.move(target, Files.createTempDirectory(root, TEMP_PREFIX), StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE);
                }
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                deleteTree(temp);
            }
        }
        removeOthers(root, target);
    }

    private static String marker(Path target) {
        try {
            return Files.readString(target.resolve(MARKER), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    private static void copyTree(Path source, Path destination) throws IOException {
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                Files.createDirectories(destination.resolve(source.relativize(dir).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.copy(file, destination.resolve(source.relativize(file).toString()));
                return FileVisitResult.CONTINUE;
            }
        });
    }

    /** Removes the folders of other versions and the leftovers of an interrupted copy; a failure to do so is ignored. */
    private static void removeOthers(Path root, Path keep) {
        try (Stream<Path> children = Files.list(root)) {
            children.filter(Files::isDirectory).filter(child -> !child.equals(keep)).forEach(Documentation::deleteTree);
        } catch (IOException e) {
            // old folders are only clutter
        }
    }

    private static void deleteTree(Path directory) {
        if (!Files.exists(directory)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException e) {
            // best effort
        }
    }

    private static void notify(Messages messages, Window owner, String text) {
        Alert alert = new Alert(Alert.AlertType.WARNING, text,
                new ButtonType(messages.get("common.close"), ButtonData.CANCEL_CLOSE));
        alert.initOwner(owner);
        alert.setHeaderText(null);
        alert.setTitle(messages.get("common.help"));
        alert.getDialogPane().setId("helpDialog");
        alert.show();
    }
}
