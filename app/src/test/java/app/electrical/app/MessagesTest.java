package app.electrical.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.electrical.app.i18n.Messages;
import app.electrical.core.validation.Violation;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class MessagesTest {

    @Test
    void bothLanguagesHaveTheSameKeys() {
        ResourceBundle uk = Messages.bundle(Messages.UK);
        ResourceBundle en = Messages.bundle(Messages.EN);

        assertThat(new TreeSet<>(Collections.list(en.getKeys())))
                .isEqualTo(new TreeSet<>(Collections.list(uk.getKeys())));
    }

    @Test
    void everyTextOfOneLanguageUsesThePlaceholdersOfTheOther() {
        ResourceBundle uk = Messages.bundle(Messages.UK);
        ResourceBundle en = Messages.bundle(Messages.EN);

        for (String key : uk.keySet()) {
            assertThat(placeholders(en.getString(key))).as(key).isEqualTo(placeholders(uk.getString(key)));
        }
    }

    private static TreeSet<String> placeholders(String text) {
        TreeSet<String> found = new TreeSet<>();
        var matcher = java.util.regex.Pattern.compile("\\{(\\w+)}").matcher(text);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }

    @Test
    void ukrainianIsTheDefaultAndNamedPlaceholdersAreFilled() {
        Messages messages = new Messages();

        assertThat(messages.locale()).isEqualTo(Messages.UK);
        assertThat(messages.get("panels.pagination.page", "page", 2, "pages", 5)).isEqualTo("Сторінка 2 з 5");
    }

    @Test
    void changingTheLanguageSwitchesTheTexts() {
        Messages messages = new Messages();

        messages.setLocale(Messages.EN);

        assertThat(messages.get("panels.myPanels")).isEqualTo("My panels");
    }

    @Test
    void anUnsupportedLanguageIsRefused() {
        assertThatThrownBy(() -> new Messages().setLocale(Locale.GERMAN)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aMissingKeyShowsAsTheKeyInsteadOfFailing() {
        assertThat(new Messages().get("no.such.key")).isEqualTo("!no.such.key!");
    }

    @Test
    void aViolationIsDescribedByCodeWithItsParameters() {
        Messages messages = new Messages();

        assertThat(messages.describe(new Violation("name", "name.too_long", Map.of("max", 100))))
                .isEqualTo("Назва має містити не більше 100 символів.");
        assertThat(messages.describe(new Violation("x", "no.such_code", Map.of()))).contains("no.such_code");
    }
}
