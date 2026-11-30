package app.electrical.app.update;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.electrical.app.update.UpdateException.Kind;
import java.io.IOException;
import org.junit.jupiter.api.Test;

class UpdateCheckerTest {

    private static final String LATEST = "https://api.github.com/repos/szelenko/electrical-java/releases/latest";

    private static FakeTransport releasing(String tag) {
        FakeTransport transport = new FakeTransport();
        transport.texts.put(LATEST, "{\"tag_name\":\"" + tag + "\",\"html_url\":\"https://github.com/szelenko/electrical-java/releases/tag/"
                + tag + "\"}");
        return transport;
    }

    @Test
    void aNewerReleaseIsReported() throws IOException {
        FakeTransport transport = releasing("v1.10.0");

        assertThat(new UpdateChecker(transport, new SemVer(1, 9, 9)).check()).hasValueSatisfying(
                r -> assertThat(r.version()).isEqualTo(new SemVer(1, 10, 0)));
        assertThat(transport.requested).containsExactly(LATEST);
    }

    @Test
    void theSameVersionIsUpToDate() throws IOException {
        assertThat(new UpdateChecker(releasing("v1.2.3"), new SemVer(1, 2, 3)).check()).isEmpty();
    }

    @Test
    void anOlderReleaseIsNotOffered() throws IOException {
        assertThat(new UpdateChecker(releasing("v1.2.3"), new SemVer(2, 0, 0)).check()).isEmpty();
    }

    @Test
    void aPrereleaseIsNotOffered() throws IOException {
        FakeTransport transport = new FakeTransport();
        transport.texts.put(LATEST, "{\"tag_name\":\"v9.0.0\",\"prerelease\":true,\"html_url\":\"https://github.com/x\"}");

        assertThat(new UpdateChecker(transport, new SemVer(1, 0, 0)).check()).isEmpty();
    }

    @Test
    void aTransportFailureIsPassedOn() {
        FakeTransport transport = new FakeTransport();

        assertThatThrownBy(() -> new UpdateChecker(transport, new SemVer(1, 0, 0)).check())
                .isInstanceOfSatisfying(UpdateException.class, e -> assertThat(e.kind()).isEqualTo(Kind.BAD_RESPONSE));
    }

    @Test
    void anUnreadableAnswerFails() {
        FakeTransport transport = new FakeTransport();
        transport.texts.put(LATEST, "<html>");

        assertThatThrownBy(() -> new UpdateChecker(transport, new SemVer(1, 0, 0)).check()).isInstanceOf(IOException.class);
    }
}
