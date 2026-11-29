package app.electrical.core.model;

/** Text helpers shared by validation and the file codec. */
public final class Text {

    private Text() {
    }

    /** Whether the text has a UTF-16 surrogate that is not part of a valid pair (it cannot be encoded as UTF-8). */
    public static boolean hasUnpairedSurrogate(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isHighSurrogate(c) && i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1))) {
                i++;
            } else if (Character.isSurrogate(c)) {
                return true;
            }
        }
        return false;
    }
}
