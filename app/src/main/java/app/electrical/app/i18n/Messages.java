package app.electrical.app.i18n;

import app.electrical.core.summary.Translate;
import app.electrical.core.validation.Violation;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.stream.Stream;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;

/**
 * User-facing texts of the current language (keys and texts follow the online locale files); the lookup itself is
 * {@link Texts}. FX thread only: use {@link #texts()} for work on another thread.
 */
public final class Messages implements Translate {

    public static final Locale UK = Locale.forLanguageTag("uk");
    public static final Locale EN = Locale.forLanguageTag("en");
    /** Supported languages; the first one is the reference and the default. */
    public static final List<Locale> SUPPORTED = List.of(UK, EN);

    private static final String BUNDLE = "app.electrical.app.i18n.messages";

    private final ObjectProperty<Locale> locale = new SimpleObjectProperty<>(UK);
    private Texts texts = texts(UK);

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
        texts = texts(newLocale);
        locale.set(newLocale);
    }

    private static Texts texts(Locale language) {
        return new Texts(language, bundle(language));
    }

    /** The bundle of a language (also for tests that compare the languages). */
    public static ResourceBundle bundle(Locale language) {
        return ResourceBundle.getBundle(BUNDLE, language);
    }

    /** The texts of the current language as an immutable snapshot (usable off the FX thread). */
    public Texts texts() {
        return texts;
    }

    /** The text of {@code key}; see {@link Texts#get}. */
    @Override
    public String get(String key, Object... namedArgs) {
        return texts.get(key, namedArgs);
    }

    /** The text of a violation (by code, with its parameters); unknown codes get a generic text. */
    public String describe(Violation violation) {
        String key = "violations." + violation.code();
        if (!texts.has(key)) {
            return get("violations.unknown", "code", violation.code());
        }
        Object[] args = violation.params().entrySet().stream()
                .flatMap(e -> Stream.of(e.getKey(), e.getValue())).toArray();
        return get(key, args);
    }

    /** A date and time in the current language, in the system time zone. */
    public String dateTime(Instant instant) {
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(locale()).withZone(ZoneId.systemDefault()).format(instant);
    }
}
