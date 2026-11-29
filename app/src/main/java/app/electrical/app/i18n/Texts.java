package app.electrical.app.i18n;

import app.electrical.core.summary.Translate;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The texts of one language, immutable and safe to use on any thread. Texts use named placeholders ({@code {name}});
 * a missing key shows as {@code !key!}. A message of the form {@code one | few | many} (Ukrainian) or
 * {@code one | other} is chosen by the numeric {@code n} argument (vue-i18n's rules of the web edition). Every other
 * number argument is formatted in the language of the texts (no grouping, up to 10 fraction digits: Ukrainian
 * {@code 2,5}), like the web {@code formatNumbers}.
 */
public final class Texts implements Translate {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");
    private static final String PLURAL_SEPARATOR = " | ";
    private static final int THREE_FORMS = 3;
    private static final int MAX_FRACTION_DIGITS = 10;
    private static final String COUNT = "n";

    private final Locale locale;
    private final ResourceBundle bundle;

    Texts(Locale locale, ResourceBundle bundle) {
        this.locale = locale;
        this.bundle = bundle;
    }

    public Locale locale() {
        return locale;
    }

    boolean has(String key) {
        return bundle.containsKey(key);
    }

    /** The text of {@code key}; {@code namedArgs} are name/value pairs replacing {@code {name}}. */
    @Override
    public String get(String key, Object... namedArgs) {
        String text;
        try {
            text = bundle.getString(key);
        } catch (MissingResourceException e) {
            return "!" + key + "!";
        }
        return substitute(plural(text, namedArgs), namedArgs);
    }

    private String plural(String text, Object[] namedArgs) {
        if (!text.contains(PLURAL_SEPARATOR)) {
            return text;
        }
        Object count = null;
        for (int i = 0; i + 1 < namedArgs.length; i += 2) {
            if (COUNT.equals(namedArgs[i])) {
                count = namedArgs[i + 1];
            }
        }
        if (!(count instanceof Number number)) {
            return text;
        }
        String[] forms = text.split(Pattern.quote(PLURAL_SEPARATOR));
        return forms[Math.min(pluralIndex(Math.abs(number.intValue()), forms.length), forms.length - 1)];
    }

    private int pluralIndex(int n, int forms) {
        if (!"uk".equals(locale.getLanguage()) || forms != THREE_FORMS) {
            return n == 1 ? 0 : 1;
        }
        int mod10 = n % 10;
        int mod100 = n % 100;
        if (mod10 == 1 && mod100 != 11) {
            return 0;
        }
        if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) {
            return 1;
        }
        return 2;
    }

    /** One pass over the placeholders, so a value that itself contains {@code {name}} is never substituted again. */
    private String substitute(String text, Object[] namedArgs) {
        if (namedArgs.length == 0) {
            return text;
        }
        NumberFormat numbers = NumberFormat.getInstance(locale);
        numbers.setGroupingUsed(false);
        numbers.setMaximumFractionDigits(MAX_FRACTION_DIGITS);
        Matcher m = PLACEHOLDER.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String replacement = m.group();
            for (int i = 0; i + 1 < namedArgs.length; i += 2) {
                if (m.group(1).equals(namedArgs[i])) {
                    Object value = namedArgs[i + 1];
                    replacement = value instanceof Number number && !COUNT.equals(namedArgs[i])
                            ? numbers.format(number) : String.valueOf(value);
                    break;
                }
            }
            m.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(out);
        return out.toString();
    }
}
