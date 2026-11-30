package app.electrical.app.update;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Predicate;

/** Recognises the installation type from the environment (all inputs are parameters, so it runs anywhere). */
public final class InstallDetector {

    /** Where the Debian package puts the application (jpackage: {@code /opt/<package name>}). */
    static final Path DEB_ROOT = Path.of("/opt/electrical");

    private InstallDetector() {
    }

    /**
     * @param osName     the {@code os.name} property
     * @param appDir     the {@code APPDIR} environment variable: the mount of the running AppImage (null or blank when unset)
     * @param appImage   the {@code APPIMAGE} environment variable: the AppImage file (null or blank when unset)
     * @param javaHome   the {@code java.home} property: the bundled runtime of an installation
     * @param isFile     tells whether a path is a regular file
     */
    public static InstallType detect(String osName, String appDir, String appImage, Path javaHome, Predicate<Path> isFile) {
        String os = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
        Path home = javaHome.toAbsolutePath().normalize();
        if (os.contains("linux")) {
            // a leaked APPIMAGE variable alone must not make another program's AppImage the update target: the runtime has to
            // live inside the mount named by APPDIR and APPIMAGE has to be an existing file
            if (isRunningAppImage(appDir, appImage, home, isFile)) {
                return InstallType.APP_IMAGE;
            }
            return home.startsWith(DEB_ROOT) ? InstallType.DEB : InstallType.OTHER;
        }
        if (os.contains("windows")) {
            // the NSIS setup puts the runtime in <install dir>\runtime next to uninstall.exe; a JDK used for development has neither
            Path installDir = home.getParent();
            boolean installed = installDir != null && "runtime".equals(home.getFileName().toString())
                    && isFile.test(installDir.resolve("uninstall.exe"));
            return installed ? InstallType.WINDOWS : InstallType.OTHER;
        }
        return InstallType.OTHER;
    }

    private static boolean isRunningAppImage(String appDir, String appImage, Path home, Predicate<Path> isFile) {
        if (appDir == null || appDir.isBlank() || appImage == null || appImage.isBlank()) {
            return false;
        }
        try {
            Path mount = Path.of(appDir);
            Path image = Path.of(appImage);
            return mount.isAbsolute() && image.isAbsolute() && home.startsWith(mount.normalize()) && isFile.test(image);
        } catch (InvalidPathException e) {
            return false;
        }
    }

    /** The type of the running process. */
    public static InstallType detect() {
        return detect(System.getProperty("os.name"), System.getenv("APPDIR"), System.getenv("APPIMAGE"),
                Path.of(System.getProperty("java.home")), java.nio.file.Files::isRegularFile);
    }
}
