package app.electrical.app.update;

import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.update.UpdateException.Kind;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.file.AccessDeniedException;
import org.junit.jupiter.api.Test;

class UpdateErrorsTest {

    @Test
    void everyUpdateKindMapsToItsLowerCaseName() {
        for (Kind kind : Kind.values()) {
            assertThat(UpdateErrors.name(new UpdateException(kind, "x"))).isEqualTo(kind.name().toLowerCase());
        }
        assertThat(UpdateErrors.name(new UpdateException(Kind.RATE_LIMITED, "x"))).isEqualTo("rate_limited");
    }

    @Test
    void connectionProblemsMapToConnectFailed() {
        assertThat(UpdateErrors.name(new ConnectException())).isEqualTo("connect_failed");
        assertThat(UpdateErrors.name(new UnknownHostException("x"))).isEqualTo("connect_failed");
        assertThat(UpdateErrors.name(new HttpConnectTimeoutException("x"))).isEqualTo("connect_failed");
        assertThat(UpdateErrors.name(new UnresolvedAddressException())).isEqualTo("connect_failed");
    }

    @Test
    void timeoutsMapToTimeout() {
        assertThat(UpdateErrors.name(new HttpTimeoutException("x"))).isEqualTo("timeout");
        assertThat(UpdateErrors.name(new SocketTimeoutException("x"))).isEqualTo("timeout");
    }

    @Test
    void anAccessProblemMapsToAccessDenied() {
        assertThat(UpdateErrors.name(new AccessDeniedException("/x"))).isEqualTo("access_denied");
    }

    @Test
    void anythingElseIsFailed() {
        assertThat(UpdateErrors.name(new IOException("boom"))).isEqualTo("failed");
        assertThat(UpdateErrors.name(new IllegalStateException())).isEqualTo("failed");
    }

    @Test
    void theReasonIsTheMessageOrTheClassName() {
        assertThat(UpdateErrors.reason(new IOException("boom"))).isEqualTo("boom");
        assertThat(UpdateErrors.reason(new IOException())).isEqualTo("IOException");
        assertThat(UpdateErrors.reason(new IOException("  "))).isEqualTo("IOException");
    }

    @Test
    void everyErrorNameHasATextInBothLanguages() throws Exception {
        for (String file : new String[] {"messages_uk.properties", "messages_en.properties"}) {
            java.util.Properties p = new java.util.Properties();
            try (var in = new java.io.InputStreamReader(UpdateErrorsTest.class.getResourceAsStream("/app/electrical/app/i18n/" + file),
                    java.nio.charset.StandardCharsets.UTF_8)) {
                p.load(in);
            }
            for (String name : new String[] {"no_asset", "no_checksum", "checksum_mismatch", "bad_response",
                    "rate_limited", "timeout", "connect_failed", "access_denied", "failed"}) {
                assertThat(p.getProperty("update.error." + name)).as(file + " " + name).isNotBlank();
            }
        }
    }
}
