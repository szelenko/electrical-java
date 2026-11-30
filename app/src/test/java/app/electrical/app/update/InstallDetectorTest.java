package app.electrical.app.update;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;

class InstallDetectorTest {

    private static final String MOUNT = "/tmp/.mount_ElectrXYZ";
    private static final String IMAGE = "/home/u/Apps/Electrical.AppImage";
    private static final Path RUNTIME_IN_MOUNT = Path.of(MOUNT, "usr/lib/runtime");

    private static InstallType linux(String appDir, String appImage, Path home, String... files) {
        Set<Path> existing = Set.of(java.util.Arrays.stream(files).map(Path::of).toArray(Path[]::new));
        return InstallDetector.detect("Linux", appDir, appImage, home, existing::contains);
    }

    @Test
    void aRuntimeInsideTheMountWithAnExistingImageIsAnAppImage() {
        assertThat(linux(MOUNT, IMAGE, RUNTIME_IN_MOUNT, IMAGE)).isEqualTo(InstallType.APP_IMAGE);
    }

    @Test
    void aLeakedAppImageVariableWithoutAppDirIsNotAnAppImage() {
        assertThat(linux(null, IMAGE, RUNTIME_IN_MOUNT, IMAGE)).isEqualTo(InstallType.OTHER);
        assertThat(linux("", IMAGE, RUNTIME_IN_MOUNT, IMAGE)).isEqualTo(InstallType.OTHER);
        assertThat(linux("  ", IMAGE, RUNTIME_IN_MOUNT, IMAGE)).isEqualTo(InstallType.OTHER);
    }

    @Test
    void anAppDirWithoutTheImageVariableIsNotAnAppImage() {
        assertThat(linux(MOUNT, null, RUNTIME_IN_MOUNT, IMAGE)).isEqualTo(InstallType.OTHER);
        assertThat(linux(MOUNT, " ", RUNTIME_IN_MOUNT, IMAGE)).isEqualTo(InstallType.OTHER);
    }

    @Test
    void aRuntimeOutsideTheMountIsNotAnAppImage() {
        assertThat(linux(MOUNT, IMAGE, Path.of("/usr/lib/jvm/jdk-25"), IMAGE)).isEqualTo(InstallType.OTHER);
        assertThat(linux(MOUNT, IMAGE, Path.of(MOUNT + "-other/usr/lib/runtime"), IMAGE)).isEqualTo(InstallType.OTHER);
        assertThat(linux(MOUNT, IMAGE, Path.of(MOUNT, "../escape/runtime"), IMAGE)).isEqualTo(InstallType.OTHER);
    }

    @Test
    void aMissingImageFileIsNotAnAppImage() {
        assertThat(linux(MOUNT, IMAGE, RUNTIME_IN_MOUNT)).isEqualTo(InstallType.OTHER);
    }

    @Test
    void relativeOrInvalidPathsAreNotAnAppImage() {
        assertThat(linux("relative/mount", IMAGE, RUNTIME_IN_MOUNT, IMAGE)).isEqualTo(InstallType.OTHER);
        assertThat(linux(MOUNT, "Electrical.AppImage", RUNTIME_IN_MOUNT, "Electrical.AppImage")).isEqualTo(InstallType.OTHER);
        assertThat(linux("/bad\0path", IMAGE, RUNTIME_IN_MOUNT, IMAGE)).isEqualTo(InstallType.OTHER);
    }

    @Test
    void aRuntimeUnderOptElectricalIsADeb() {
        assertThat(linux(null, null, Path.of("/opt/electrical/lib/runtime"))).isEqualTo(InstallType.DEB);
        assertThat(linux(null, null, Path.of("/opt/electrical"))).isEqualTo(InstallType.DEB);
    }

    @Test
    void otherOptDirectoriesAreNotADeb() {
        assertThat(linux(null, null, Path.of("/opt/electrical-other/lib/runtime"))).isEqualTo(InstallType.OTHER);
        assertThat(linux(null, null, Path.of("/opt/other/lib/runtime"))).isEqualTo(InstallType.OTHER);
        assertThat(linux(null, null, Path.of("/opt/electrical/../evil/runtime"))).isEqualTo(InstallType.OTHER);
    }

    @Test
    void anAppImageWinsOverADebPath() {
        assertThat(linux("/opt/electrical", IMAGE, Path.of("/opt/electrical/lib/runtime"), IMAGE)).isEqualTo(InstallType.APP_IMAGE);
    }

    @Test
    void aWindowsRuntimeNextToUninstallExeIsTheSetup() {
        Path home = Path.of("/app/Electrical/runtime");
        Set<Path> files = Set.of(Path.of("/app/Electrical/uninstall.exe"));

        assertThat(InstallDetector.detect("Windows 11", null, null, home, files::contains)).isEqualTo(InstallType.WINDOWS);
    }

    @Test
    void aWindowsJdkWithoutTheSetupLayoutIsOther() {
        Set<Path> files = Set.of(Path.of("/app/Electrical/uninstall.exe"));

        assertThat(InstallDetector.detect("Windows 11", null, null, Path.of("/app/Electrical/runtime"), p -> false))
                .isEqualTo(InstallType.OTHER);
        assertThat(InstallDetector.detect("Windows 11", null, null, Path.of("/app/Electrical/jdk"), files::contains))
                .isEqualTo(InstallType.OTHER);
        assertThat(InstallDetector.detect("Windows 11", null, null, Path.of("/runtime"), files::contains))
                .isEqualTo(InstallType.OTHER);
    }

    @Test
    void otherSystemsAreOther() {
        assertThat(InstallDetector.detect("Mac OS X", MOUNT, IMAGE, RUNTIME_IN_MOUNT, p -> true)).isEqualTo(InstallType.OTHER);
        assertThat(InstallDetector.detect(null, MOUNT, IMAGE, RUNTIME_IN_MOUNT, p -> true)).isEqualTo(InstallType.OTHER);
        assertThat(InstallDetector.detect("FreeBSD", null, null, Path.of("/opt/electrical/rt"), p -> true))
                .isEqualTo(InstallType.OTHER);
    }
}
