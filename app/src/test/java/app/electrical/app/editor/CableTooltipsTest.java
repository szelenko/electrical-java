package app.electrical.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.i18n.Messages;
import app.electrical.app.testing.Sample;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.OutputLoad;
import app.electrical.core.model.PanelContent;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The hover texts of the cable boxes: the decimals follow the language (comma in uk, dot in en). */
class CableTooltipsTest {

    private final Messages messages = new Messages();

    private static PanelContent withRating(int voltageTenths, int frequencyHundredths, int crossSectionHundredths) {
        PanelContent base = Sample.content();
        InputCable old = base.inputCables().get(0);
        InputCable cable = new InputCable(old.id(), "Ввід", voltageTenths, frequencyHundredths, crossSectionHundredths,
                old.wires());
        OutputCable output = new OutputCable("00000000-0000-4000-8000-000000000901", "", "Розетки кухні",
                OutputLoad.SOCKET, List.of(base.inputCables().get(0).wires().get(0)));
        return new PanelContent(base.railWidthModules(), base.inputCableSide(), base.outputCableSide(),
                List.of(cable), List.of(output), base.terminalRow(), base.bottomTerminalRow(), base.rails(),
                base.wires());
    }

    @Test
    void ukrainianShowsTheCrossSectionWithACommaAndTheUnits() {
        PanelContent content = withRating(2300, 5000, 250);

        Map<String, String> tooltips = CableTooltips.of(messages.texts(), content);

        assertThat(tooltips.get(content.inputCables().get(0).id())).contains("230 В / 50 Гц / 2,5 мм²")
                .doesNotContain("2.5");
    }

    @Test
    void englishShowsTheCrossSectionWithADot() {
        messages.setLocale(Messages.EN);
        PanelContent content = withRating(2300, 5000, 250);

        Map<String, String> tooltips = CableTooltips.of(messages.texts(), content);

        assertThat(tooltips.get(content.inputCables().get(0).id())).contains("230 V / 50 Hz / 2.5 mm²")
                .doesNotContain("2,5");
    }

    @Test
    void everyDecimalOfTheRatingFollowsTheLanguage() {
        PanelContent content = withRating(2305, 4995, 75);
        String id = content.inputCables().get(0).id();

        assertThat(CableTooltips.of(messages.texts(), content).get(id)).contains("230,5 В / 49,95 Гц / 0,75 мм²");
        messages.setLocale(Messages.EN);
        assertThat(CableTooltips.of(messages.texts(), content).get(id)).contains("230.5 V / 49.95 Hz / 0.75 mm²");
    }

    @Test
    void aWholeValueHasNoDecimalSeparatorInEitherLanguage() {
        PanelContent content = withRating(4000, 5000, 600);
        String id = content.inputCables().get(0).id();

        assertThat(CableTooltips.of(messages.texts(), content).get(id)).contains("400 В / 50 Гц / 6 мм²");
        messages.setLocale(Messages.EN);
        assertThat(CableTooltips.of(messages.texts(), content).get(id)).contains("400 V / 50 Hz / 6 mm²");
    }

    @Test
    void theHeadJoinsTheCaptionAndTheLabelAndAnOutputCableShowsItsDescription() {
        PanelContent content = withRating(2300, 5000, 250);

        Map<String, String> tooltips = CableTooltips.of(messages.texts(), content);

        assertThat(tooltips.get(content.inputCables().get(0).id())).startsWith(
                messages.get("editor.canvas.inputCaption", "n", 1) + " · Ввід — ");
        assertThat(tooltips.get(content.outputCables().get(0).id())).contains("Розетки кухні")
                .startsWith(messages.get("editor.canvas.outputCaption", "n", 1) + " — ");
    }
}
