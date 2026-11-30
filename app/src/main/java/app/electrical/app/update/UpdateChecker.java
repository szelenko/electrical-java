package app.electrical.app.update;

import java.io.IOException;
import java.net.URI;
import java.util.Optional;

/** Asks GitHub Releases for the latest release and reports it when it is newer than the running version. */
public final class UpdateChecker {

    static final URI LATEST_RELEASE = URI.create("https://api.github.com/repos/szelenko/electrical-java/releases/latest");

    private final Transport transport;
    private final SemVer current;

    public UpdateChecker(Transport transport, SemVer current) {
        this.transport = transport;
        this.current = current;
    }

    /** The latest release when it is newer than the current version; empty when up to date (or the release is a draft / pre-release). */
    public Optional<Release> check() throws IOException {
        return ReleaseParser.parse(transport.fetchText(LATEST_RELEASE)).filter(release -> release.version().compareTo(current) > 0);
    }
}
