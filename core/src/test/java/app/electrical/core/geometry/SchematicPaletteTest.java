package app.electrical.core.geometry;

import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.CrossSection;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.WireColour;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Palettes, colours and styles against the web ({@code schematicColours.ts}, {@code printStyles.ts}, panel-domain "Styles"). */
class SchematicPaletteTest {

    private static List<String> values(SchematicPalette p) {
        return List.of(p.canvas(), p.sheet(), p.border(), p.rail(), p.railEdge(), p.device(), p.deviceAlt(), p.part(),
                p.partEdge(), p.partStrong(), p.frame(), p.caption(), p.muted(), p.bend(), p.selection(), p.hover(),
                p.error(), p.casing(), p.input(), p.inputFill(), p.output(), p.outputFill());
    }

    @Test
    void theLightPaletteHasTheWebLightValuesInFieldOrder() {
        assertThat(values(SchematicPalette.LIGHT)).containsExactly("#f4f6f9", "#ffffff", "#c3cad4", "#c9ced6", "#8a93a0",
                "#fafbfc", "#e8ebef", "#cfd4dc", "#8d96a3", "#aeb4bd", "#3b4658", "#1f2733", "#55606f", "#0a64d6",
                "#0a64d6", "#4f8fe0", "#b00020", "#3b4658", "#b26a00", "#fff0d0", "#0f7a63", "#d6f3ea");
    }

    @Test
    void theDarkPaletteHasTheWebDarkValuesInFieldOrder() {
        assertThat(values(SchematicPalette.DARK)).containsExactly("#16191e", "#20252c", "#3a424d", "#4a525d", "#7b8594",
                "#2b313a", "#363d48", "#434b57", "#7b8594", "#69727f", "#9aa5b4", "#e3e8ef", "#a3adbb", "#8ab4ff",
                "#8ab4ff", "#6f9be0", "#ff6b81", "#e3e8ef", "#ffb74d", "#4a3716", "#4fd1b0", "#143d34");
    }

    @Test
    void ofPicksTheDarkPaletteOnlyForADarkTheme() {
        assertThat(SchematicPalette.of(false)).isSameAs(SchematicPalette.LIGHT);
        assertThat(SchematicPalette.of(true)).isSameAs(SchematicPalette.DARK);
    }

    @Test
    void theCableBoxColoursDifferByKindInBothThemes() {
        for (SchematicPalette p : List.of(SchematicPalette.LIGHT, SchematicPalette.DARK)) {
            assertThat(p.input()).isNotEqualTo(p.output());
            assertThat(p.inputFill()).isNotEqualTo(p.outputFill());
        }
        Styles light = Styles.of(SchematicPalette.LIGHT);
        assertThat(light.cableBox(CableKind.INPUT).stroke()).isEqualTo("#b26a00");
        assertThat(light.cableBox(CableKind.INPUT).fill()).isEqualTo("#fff0d0");
        assertThat(light.cableBox(CableKind.OUTPUT).stroke()).isEqualTo("#0f7a63");
        assertThat(light.cableBoxColour(CableKind.OUTPUT)).isEqualTo("#0f7a63");
    }

    @Test
    void everyPaletteValueIsALiteralHexColour() {
        for (SchematicPalette p : List.of(SchematicPalette.LIGHT, SchematicPalette.DARK)) {
            assertThat(values(p)).allSatisfy(v -> assertThat(v).matches("#[0-9a-f]{6}"));
        }
    }

    // ---- domain colours ----

    @Test
    void theWireColoursAreTheDomainPalette() {
        assertThat(Colours.of(WireColour.BLACK)).isEqualTo("#1a1a1a");
        assertThat(Colours.of(WireColour.BROWN)).isEqualTo("#7b4a1e");
        assertThat(Colours.of(WireColour.RED)).isEqualTo("#d32f2f");
        assertThat(Colours.of(WireColour.BLUE)).isEqualTo("#1e5bd6");
        assertThat(Colours.of(WireColour.GREY)).isEqualTo("#8a8f98");
        assertThat(Colours.of(WireColour.GREEN_YELLOW)).isEqualTo("#2e9d3a");
        assertThat(Colours.YELLOW).isEqualTo("#f2c200");
        assertThat(Colours.SHORT_CIRCUIT_HALO).isEqualTo("#ff00ff");
    }

    @Test
    void anExplicitGreyIsDistinctFromTheDefaultBlockFill() {
        assertThat(Colours.itemFill(ItemColour.GREY)).isEqualTo("#8a8f98");
        assertThat(Colours.itemFill(ItemColour.DEFAULT)).isEqualTo(Colours.BLOCK_GREY).isNotEqualTo(Colours.GREY);
        assertThat(Colours.itemFill(ItemColour.BLUE)).isEqualTo("#1e5bd6");
    }

    @Test
    void busbarFeedColoursFollowTheRoles() {
        assertThat(Colours.feed(0)).isEqualTo(Colours.BROWN);
        assertThat(Colours.feed(1)).isEqualTo(Colours.BLUE);
        assertThat(Colours.feed(2)).isEqualTo(Colours.BLACK);
        assertThat(Colours.feed(3)).isEqualTo(Colours.GREY);
    }

    @Test
    void theLightChromeConstantsEqualTheLightPalette() {
        SchematicPalette p = SchematicPalette.LIGHT;
        assertThat(List.of(Colours.CANVAS, Colours.SHEET, Colours.BORDER, Colours.RAIL, Colours.RAIL_EDGE, Colours.DEVICE,
                Colours.DEVICE_ALT, Colours.PART, Colours.PART_EDGE, Colours.PART_STRONG, Colours.FRAME, Colours.CAPTION,
                Colours.MUTED, Colours.INPUT, Colours.INPUT_FILL, Colours.OUTPUT, Colours.OUTPUT_FILL))
                .containsExactly(p.canvas(), p.sheet(), p.border(), p.rail(), p.railEdge(), p.device(), p.deviceAlt(),
                        p.part(), p.partEdge(), p.partStrong(), p.frame(), p.caption(), p.muted(), p.input(),
                        p.inputFill(), p.output(), p.outputFill());
    }

    // ---- styles ----

    @Test
    void wireWidthFollowsTheCrossSectionMapping() {
        assertThat(Styles.wireWidth(CrossSection.MM2_1)).isEqualTo(13);
        assertThat(Styles.wireWidth(CrossSection.MM2_1_5)).isEqualTo(13);
        assertThat(Styles.wireWidth(CrossSection.MM2_2_5)).isEqualTo(15);
        assertThat(Styles.wireWidth(CrossSection.MM2_4)).isEqualTo(18);
        assertThat(Styles.wireWidth(CrossSection.MM2_6)).isEqualTo(22);
    }

    @Test
    void theLightStylesMirrorThePrintStylesOfTheWeb() {
        Styles s = Styles.of(SchematicPalette.LIGHT);

        assertThat(s.sheet).isEqualTo(Style.box("#ffffff", "#c3cad4", 4));
        assertThat(s.rail).isEqualTo(Style.box("#c9ced6", "#8a93a0", 4));
        assertThat(s.groove).isEqualTo(Style.line("#8a93a0", 6));
        assertThat(s.rowBand).isEqualTo(Style.box("#3b4658", "#8a93a0", 4).withFillOpacity(0.05).withDash(20, 12));
        assertThat(s.blockBar).isEqualTo(Style.line("#3b4658", 8));
        assertThat(s.terminal).isEqualTo(Style.box("#ffffff", "#3b4658", 6));
        assertThat(s.front).isEqualTo(Style.box("#ffffff", "#c9ced6", 4));
        assertThat(s.deviceBody(true)).isEqualTo(Style.box("#fafbfc", "#3b4658", 6));
        assertThat(s.deviceBody(false)).isEqualTo(Style.box("#e8ebef", "#3b4658", 6));
        assertThat(s.atsBody).isEqualTo(Style.box("#fafbfc", "#3b4658", 6));
        assertThat(s.atsCover).isEqualTo(Style.fill("#aeb4bd"));
        assertThat(s.blockBody("#cfd4dc")).isEqualTo(Style.box("#cfd4dc", "#3b4658", 6));
        assertThat(Styles.busbar("#cfd4dc")).isEqualTo(Style.box("#cfd4dc", "#5c4306", 4));
        assertThat(Styles.STRIPES).isEqualTo(Style.box("none", "#f2c200", 12).withDash(30, 30));
        assertThat(Styles.TEST_BUTTON).isEqualTo(Style.box("#f2c200", "#8a6d00", 4));
        assertThat(Styles.ATS_HANDLE).isEqualTo(Style.box("#c62828", "#7f1717", 5));
        assertThat(Styles.lever(true)).isEqualTo(Style.fill("#c62828"));
        assertThat(Styles.lever(false)).isEqualTo(Style.fill("#2b2f36"));
        assertThat(s.led(true)).isEqualTo(Style.fill("#2e9d3a"));
        assertThat(s.led(false)).isEqualTo(Style.fill("#aeb4bd"));
        assertThat(s.atsLed(true)).isEqualTo(Style.box("#2e9d3a", "#3b4658", 3));
        assertThat(s.stateWindow(true)).isEqualTo(Style.box("#2e9d3a", "#3b4658", 4));
        assertThat(s.io(true)).isEqualTo("#1f2733");
        assertThat(s.io(false)).isEqualTo("#aeb4bd");
    }

    @Test
    void theDarkStylesUseTheDarkChromeButKeepTheDomainColours() {
        Styles dark = Styles.of(SchematicPalette.DARK);
        Styles light = Styles.of(SchematicPalette.LIGHT);

        assertThat(dark.sheet.fill()).isEqualTo("#20252c");
        assertThat(dark.sheet).isNotEqualTo(light.sheet);
        assertThat(dark.deviceBody(true).stroke()).isEqualTo("#9aa5b4");
        // domain and fixed colours are not themed
        assertThat(dark.led(true)).isEqualTo(light.led(true));
        assertThat(Styles.lever(true)).isEqualTo(Style.fill(Styles.LEVER_ON));
        assertThat(Colours.of(WireColour.BROWN)).isEqualTo("#7b4a1e");
        assertThat(Styles.STRIPES.stroke()).isEqualTo("#f2c200");
    }

    @Test
    void stylesOfTheSamePaletteAreShared() {
        assertThat(Styles.of(SchematicPalette.LIGHT)).isSameAs(Styles.of(SchematicPalette.LIGHT));
        assertThat(Styles.of(SchematicPalette.of(true))).isSameAs(Styles.of(SchematicPalette.DARK));
    }

    @Test
    void aCustomPaletteGetsItsOwnStyles() {
        SchematicPalette custom = new SchematicPalette("#000001", "#000002", "#000003", "#000004", "#000005",
                "#000006", "#000007", "#000008", "#000009", "#00000a", "#00000b", "#00000c", "#00000d", "#00000e",
                "#00000f", "#000010", "#000011", "#000012", "#000013", "#000014", "#000015", "#000016");

        Styles s = Styles.of(custom);

        assertThat(s.sheet.fill()).isEqualTo("#000002");
        assertThat(s.palette()).isEqualTo(custom);
    }

    @Test
    void styleHelpersReportFillAndStroke() {
        assertThat(Style.fill("#fff").hasFill()).isTrue();
        assertThat(Style.fill("#fff").hasStroke()).isFalse();
        assertThat(Style.line("#000", 5).hasStroke()).isTrue();
        assertThat(Style.line("#000", 5).hasFill()).isFalse();
        assertThat(Style.line("#000", 0).hasStroke()).isFalse();
        assertThat(Style.box(Style.NONE, Style.NONE, 4).hasFill()).isFalse();
        assertThat(Style.box(Style.NONE, Style.NONE, 4).hasStroke()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(WireColour.class)
    void everyWireColourHasALiteralHex(WireColour colour) {
        assertThat(Colours.of(colour)).matches("#[0-9a-f]{6}");
    }
}
