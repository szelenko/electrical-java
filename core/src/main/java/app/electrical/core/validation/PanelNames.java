package app.electrical.core.validation;

import java.text.Normalizer;
import java.util.Locale;

/** Normalisation and uniqueness key of a panel name (trimmed, NFC; compared case-insensitively). */
public final class PanelNames {

    private PanelNames() {
    }

    /** Trims the ASCII whitespace PHP's trim removes (the online rule) and normalises to NFC. */
    public static String normalize(String raw) {
        int start = 0;
        int end = raw.length();
        while (start < end && isTrimmed(raw.charAt(start))) {
            start++;
        }
        while (end > start && isTrimmed(raw.charAt(end - 1))) {
            end--;
        }
        return Normalizer.normalize(raw.substring(start, end), Normalizer.Form.NFC);
    }

    /** The key two names collide on: the normalised name, lower-cased. */
    public static String uniquenessKey(String raw) {
        return normalize(raw).toLowerCase(Locale.ROOT);
    }

    private static boolean isTrimmed(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\0' || c == 0x0B;
    }
}
