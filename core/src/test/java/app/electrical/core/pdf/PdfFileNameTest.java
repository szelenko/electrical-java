package app.electrical.core.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The download name {@code <name>_<dd-mm-yyyy_HH-mm>.pdf} (web {@code pdfFileName} / backend {@code PdfFilename}). */
class PdfFileNameTest {

    private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 11, 28, 23, 54, 0, 0, ZoneId.of("UTC"));

    @Test
    void theNameKeepsSpacesAndCyrillicAndEndsWithTheExportMoment() {
        assertThat(PdfFileName.of("щит 1", NOW)).isEqualTo("щит 1_28-11-2026_23-54.pdf");
    }

    @Test
    void dayMonthHourAndMinuteAreZeroPadded() {
        ZonedDateTime early = ZonedDateTime.of(2026, 1, 5, 7, 4, 59, 0, ZoneId.of("UTC"));

        assertThat(PdfFileName.of("A", early)).isEqualTo("A_05-01-2026_07-04.pdf");
    }

    @Test
    void theMomentIsFormattedInTheZoneOfTheGivenTime() {
        ZonedDateTime kyiv = NOW.withZoneSameInstant(ZoneId.of("Europe/Kyiv"));

        assertThat(PdfFileName.of("P", kyiv)).isEqualTo("P_29-11-2026_01-54.pdf");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "\\", ":", "*", "?", "\"", "<", ">", "|", "%"})
    void everyCharacterIllegalInAFileNameBecomesAnUnderscore(String illegal) {
        assertThat(PdfFileName.of("a" + illegal + "b", NOW)).isEqualTo("a_b_28-11-2026_23-54.pdf");
    }

    @Test
    void controlCharactersAreReplacedToo() {
        assertThat(PdfFileName.of("a\u0000b\nc\u007fd", NOW)).isEqualTo("a_b_c_d_28-11-2026_23-54.pdf");
    }

    @Test
    void aBlankNameFallsBackToPanel() {
        assertThat(PdfFileName.of("   ", NOW)).isEqualTo("panel_28-11-2026_23-54.pdf");
        assertThat(PdfFileName.of("...", NOW)).isEqualTo("panel_28-11-2026_23-54.pdf");
    }

    @Test
    void aWindowsDeviceNameGetsAPrefix() {
        assertThat(PdfFileName.of("CON", NOW)).isEqualTo("_CON_28-11-2026_23-54.pdf");
        assertThat(PdfFileName.of("lpt1", NOW)).startsWith("_lpt1_");
    }

    @Test
    void aVeryLongNameIsCutWithoutBreakingACharacter() {
        String name = "Щ".repeat(150);

        String file = PdfFileName.of(name, NOW);

        assertThat(file).endsWith("_28-11-2026_23-54.pdf");
        String stem = file.substring(0, file.length() - "_28-11-2026_23-54.pdf".length());
        assertThat(stem.getBytes(java.nio.charset.StandardCharsets.UTF_8).length).isLessThanOrEqualTo(200);
        assertThat(stem).matches("Щ+");
    }

    @Test
    void trailingDotsAndSpacesOfTheNameAreCut() {
        assertThat(PdfFileName.of("name. .", NOW)).isEqualTo("name_28-11-2026_23-54.pdf");
    }
}
