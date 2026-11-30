package app.electrical.core.storage;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Turns free text (a panel name) into a safe file name part, the way the web backend's {@code PdfFilename} does. */
public final class FileNames {

    /** Characters that are not allowed in file names on some platform, plus {@code %}, replaced by {@code _}. */
    private static final Pattern UNSAFE = Pattern.compile("[/\\\\:*?\"<>|%\\p{Cntrl}]");
    private static final Set<String> WINDOWS_RESERVED = Set.of("CON", "PRN", "AUX", "NUL",
            "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9");
    private static final int MAX_BYTES = 200;
    private static final String FALLBACK = "panel";

    private FileNames() {
    }

    /**
     * {@code / \ : * ? " < > | %} and control characters become {@code _}; trailing dots and spaces are cut (and
     * leading spaces); a Windows device name gets a {@code _} prefix; the result is at most 200 UTF-8 bytes (never
     * cut inside a character); an empty result is {@code panel}.
     */
    public static String sanitise(String text) {
        String name = cutBytes(UNSAFE.matcher(text).replaceAll("_").strip(), MAX_BYTES);
        name = stripTrailingDotsAndSpaces(name);
        if (name.isEmpty()) {
            return FALLBACK;
        }
        int dot = name.indexOf('.');
        String stem = dot < 0 ? name : name.substring(0, dot);
        return WINDOWS_RESERVED.contains(stem.strip().toUpperCase(Locale.ROOT)) ? "_" + name : name;
    }

    private static String stripTrailingDotsAndSpaces(String name) {
        int end = name.length();
        while (end > 0 && (name.charAt(end - 1) == '.' || isSpace(name.charAt(end - 1)))) {
            end--;
        }
        return name.substring(0, end);
    }

    /** Unicode White_Space plus category Z (covers U+00A0, U+2007, U+202F, which {@code isWhitespace} excludes). */
    private static boolean isSpace(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    private static String cutBytes(String text, int maxBytes) {
        int bytes = 0;
        int end = 0;
        while (end < text.length()) {
            int cp = text.codePointAt(end);
            int size = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
            if (bytes + size > maxBytes) {
                break;
            }
            bytes += size;
            end += Character.charCount(cp);
        }
        return text.substring(0, end);
    }

    /**
     * The stem of a bundle entry name (without {@code .json}), the shared "Bundle entry names" rule: every Unicode
     * control character and each of {@code \ / : * ? " < > | %} becomes {@code _}, leading dots become {@code _},
     * trailing dots and whitespace are cut, at most 200 UTF-8 bytes on a code-point boundary (then cut again), an
     * empty result is {@code panel}, a Windows reserved base name gets a {@code _} prefix.
     */
    static String bundleEntryStem(String text) {
        StringBuilder replaced = new StringBuilder(text.length());
        boolean leading = true;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (leading && cp == '.') {
                replaced.append('_');
                continue;
            }
            leading = false;
            boolean unsafe = Character.getType(cp) == Character.CONTROL || "\\/:*?\"<>|%".indexOf(cp) >= 0;
            replaced.appendCodePoint(unsafe ? '_' : cp);
        }
        String name = stripTrailingDotsAndSpaces(cutBytes(stripTrailingDotsAndSpaces(replaced.toString()), MAX_BYTES));
        if (name.isEmpty()) {
            return FALLBACK;
        }
        int dot = name.indexOf('.');
        String stem = dot < 0 ? name : name.substring(0, dot);
        return WINDOWS_RESERVED.contains(stem.strip().toUpperCase(Locale.ROOT)) ? "_" + name : name;
    }
}
