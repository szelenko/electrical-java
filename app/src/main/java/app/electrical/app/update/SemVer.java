package app.electrical.app.update;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A release version {@code major.minor.patch} (an optional leading {@code v}); pre-release and build suffixes are not versions. */
public record SemVer(int major, int minor, int patch) implements Comparable<SemVer> {

    private static final Pattern PATTERN = Pattern.compile("v?(0|[1-9]\\d{0,8})\\.(0|[1-9]\\d{0,8})\\.(0|[1-9]\\d{0,8})");

    public SemVer {
        if (major < 0 || minor < 0 || patch < 0) {
            throw new IllegalArgumentException("A version part must not be negative");
        }
    }

    /** The version in {@code text} (e.g. {@code v1.2.3} or {@code 1.2.3}), or empty when it is not exactly that. */
    public static Optional<SemVer> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }
        Matcher matcher = PATTERN.matcher(text.strip());
        if (!matcher.matches()) {
            return Optional.empty();
        }
        return Optional.of(new SemVer(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
                Integer.parseInt(matcher.group(3))));
    }

    @Override
    public int compareTo(SemVer other) {
        int byMajor = Integer.compare(major, other.major);
        if (byMajor != 0) {
            return byMajor;
        }
        int byMinor = Integer.compare(minor, other.minor);
        return byMinor != 0 ? byMinor : Integer.compare(patch, other.patch);
    }

    /** {@code major.minor.patch}, without the {@code v}. */
    @Override
    public String toString() {
        return major + "." + minor + "." + patch;
    }
}
