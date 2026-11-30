package app.electrical.app.update;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class InstallTypeTest {

    private static final SemVer V = new SemVer(1, 2, 3);

    @Test
    void everyDownloadableTypeHasItsContractAssetName() {
        assertThat(InstallType.APP_IMAGE.assetName(V)).contains("Electrical-1.2.3-x86_64.AppImage");
        assertThat(InstallType.DEB.assetName(V)).contains("electrical_1.2.3_amd64.deb");
        assertThat(InstallType.WINDOWS.assetName(V)).contains("Electrical-Setup-1.2.3.exe");
    }

    @Test
    void otherHasNoAsset() {
        assertThat(InstallType.OTHER.assetName(V)).isEmpty();
    }
}
