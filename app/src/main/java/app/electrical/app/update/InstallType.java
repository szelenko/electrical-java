package app.electrical.app.update;

import java.util.Optional;

/** How this copy of the application was installed, which decides how it can be updated. */
public enum InstallType {
    /** A portable AppImage: the file is replaced. */
    APP_IMAGE,
    /** The Debian package in {@code /opt/electrical}: root is needed, the package installer does it. */
    DEB,
    /** The per-user Windows setup: the new setup updates in place. */
    WINDOWS,
    /** Anything else (macOS, a development run, unknown): the user is only told and sent to the release page. */
    OTHER;

    /** The release asset that updates this kind of installation, or empty for {@link #OTHER}. */
    public Optional<String> assetName(SemVer version) {
        return switch (this) {
            case APP_IMAGE -> Optional.of("Electrical-" + version + "-x86_64.AppImage");
            case DEB -> Optional.of("electrical_" + version + "_amd64.deb");
            case WINDOWS -> Optional.of("Electrical-Setup-" + version + ".exe");
            case OTHER -> Optional.empty();
        };
    }
}
