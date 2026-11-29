package app.electrical.app.i18n;

import app.electrical.core.validation.Violation;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;

/**
 * User-facing texts of the current language (keys and texts follow the online locale files). Texts use named
 * placeholders ({@code {name}}); a missing key shows as {@code !key!} instead of failing.
 */
public final class Messages {

    public static final Locale UK = Locale.forLanguageTag("uk");
    public static final Locale EN = Locale.forLanguageTag("en");
    /** Supported languages; the first one is the reference and the default. */
    public static final List<Locale> SUPPORTED = List.of(UK, EN);

    private static final String BUNDLE = "app.electrical.app.i18n.messages";

    private final ObjectProperty<Locale> locale = new SimpleObjectProperty<>(UK);
    private ResourceBundle bundle = ResourceBundle.getBundle(BUNDLE, UK);

    public ObjectProperty<Locale> localeProperty() {
        return locale;
    }

    public Locale locale() {
        return locale.get();
    }

    public void setLocale(Locale newLocale) {
        if (!SUPPORTED.contains(newLocale)) {
            throw new IllegalArgumentException("Unsupported language: " + newLocale);
        }
        bundle = ResourceBundle.getBundle(BUNDLE, newLocale);
        locale.set(newLocale);
    }

    /** The bundle of a language (also for tests that compare the languages). */
    public static ResourceBundle bundle(Locale language) {
        return ResourceBundle.getBundle(BUNDLE, language);
    }

    /** The text of {@code key}; {@code namedArgs} are name/value pairs replacing {@code {name}}. */
    public String get(String key, Object... namedArgs) {
        String text;
        try {
            text = bundle.getString(key);
        } catch (MissingResourceException e) {
            return "!" + key + "!";
        }
        return substitute(text, namedArgs);
    }

    /** The text of a violation (by code, with its parameters); unknown codes get a generic text. */
    public String describe(Violation violation) {
        String key = "violations." + violation.code();
        if (!bundle.containsKey(key)) {
            return get("violations.unknown", "code", violation.code());
        }
        Object[] args = violation.params().entrySet().stream()
                .flatMap(e -> java.util.stream.Stream.of(e.getKey(), e.getValue())).toArray();
        return get(key, args);
    }

    /** A date and time in the current language, in the system time zone. */
    public String dateTime(Instant instant) {
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(locale()).withZone(ZoneId.systemDefault()).format(instant);
    }

    static String substitute(String text, Object... namedArgs) {
        String result = text;
        for (int i = 0; i + 1 < namedArgs.length; i += 2) {
            result = result.replace("{" + namedArgs[i] + "}", String.valueOf(namedArgs[i + 1]));
        }
        return result;
    }
}
