package app.electrical.app.update;

import app.electrical.app.update.UpdateException.Kind;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * {@link Transport} over {@link HttpClient}: https only, the system proxy, a total deadline for small documents, an idle
 * timeout and a size cap for downloads, a generic User-Agent and no other data sent.
 */
public final class HttpTransport implements Transport {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration TEXT_DEADLINE = Duration.ofSeconds(60);
    private static final Duration IDLE_TIMEOUT = Duration.ofSeconds(60);
    private static final long WATCHDOG_PERIOD_SECONDS = 5;
    private static final int MAX_TEXT_BYTES = 2 * 1024 * 1024;
    /** No release file is larger (the runtime with the offline documentation is about a hundred MiB). */
    static final long MAX_DOWNLOAD_BYTES = 512L * 1024 * 1024;
    private static final int BUFFER = 64 * 1024;

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .proxy(ProxySelector.getDefault())
            .build();
    private final String userAgent;

    /** @param version the application version, only for the User-Agent {@code Electrical/<version>} */
    public HttpTransport(String version) {
        this.userAgent = version.isBlank() ? "Electrical" : "Electrical/" + version;
    }

    @Override
    public String fetchText(URI uri) throws IOException {
        HttpRequest request = request(uri, "application/vnd.github+json, text/plain, */*");
        // the request timeout covers only the wait for the headers; the future gives the whole exchange one deadline
        CompletableFuture<HttpResponse<byte[]>> future = client.sendAsync(request,
                HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofByteArray(), MAX_TEXT_BYTES + 1L));
        try {
            HttpResponse<byte[]> response = future.get(TEXT_DEADLINE.toSeconds(), TimeUnit.SECONDS);
            checkStatus(response.statusCode());
            if (response.body().length > MAX_TEXT_BYTES) {
                throw new UpdateException(Kind.BAD_RESPONSE, "The response is too large");
            }
            return new String(response.body(), StandardCharsets.UTF_8);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new UpdateException(Kind.TIMEOUT, "No answer within " + TEXT_DEADLINE.toSeconds() + " s");
        } catch (ExecutionException e) {
            throw e.getCause() instanceof IOException io ? io : new IOException(e.getCause());
        } catch (CancellationException e) {
            throw new IOException("Cancelled", e);
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        }
    }

    @Override
    public void download(URI uri, Path target, long expectedSize, DownloadProgress progress) throws IOException {
        long limit = expectedSize > 0 ? Math.min(expectedSize, MAX_DOWNLOAD_BYTES) : MAX_DOWNLOAD_BYTES;
        HttpResponse<InputStream> response = send(uri, "application/octet-stream");
        AtomicLong lastActivity = new AtomicLong(System.nanoTime());
        AtomicBoolean idle = new AtomicBoolean();
        ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "electrical-update-watchdog");
            thread.setDaemon(true);
            return thread;
        });
        try (InputStream in = response.body(); OutputStream out = Files.newOutputStream(target)) {
            // a read blocked on a silent connection is released by closing the stream
            watchdog.scheduleAtFixedRate(() -> {
                if (System.nanoTime() - lastActivity.get() > IDLE_TIMEOUT.toNanos()) {
                    idle.set(true);
                    try {
                        in.close();
                    } catch (IOException e) {
                        // the read fails anyway
                    }
                }
            }, WATCHDOG_PERIOD_SECONDS, WATCHDOG_PERIOD_SECONDS, TimeUnit.SECONDS);
            long announced = response.headers().firstValueAsLong("Content-Length").orElse(-1);
            if (announced > limit) {
                throw new UpdateException(Kind.BAD_RESPONSE, "The file is larger than expected");
            }
            long done = 0;
            byte[] buffer = new byte[BUFFER];
            for (int read = in.read(buffer); read >= 0; read = in.read(buffer)) {
                lastActivity.set(System.nanoTime());
                if (progress.cancelled()) {
                    throw new UpdateException(Kind.CANCELLED, "Cancelled");
                }
                done += read;
                if (done > limit) {
                    throw new UpdateException(Kind.BAD_RESPONSE, "The file is larger than expected");
                }
                out.write(buffer, 0, read);
                progress.update(done, announced);
            }
            if ((announced >= 0 && done != announced) || (expectedSize > 0 && done != expectedSize)) {
                throw new UpdateException(Kind.BAD_RESPONSE, "The file is incomplete: " + done + " bytes");
            }
        } catch (IOException e) {
            if (idle.get() && !(e instanceof UpdateException)) {
                throw new UpdateException(Kind.TIMEOUT, "The download stalled");
            }
            throw e;
        } finally {
            watchdog.shutdownNow();
        }
    }

    private HttpRequest request(URI uri, String accept) throws IOException {
        if (!"https".equals(uri.getScheme())) {
            throw new UpdateException(Kind.BAD_RESPONSE, "Only https addresses are used");
        }
        return HttpRequest.newBuilder(uri)
                .timeout(TEXT_DEADLINE)
                .header("Accept", accept)
                .header("User-Agent", userAgent)
                .GET()
                .build();
    }

    private HttpResponse<InputStream> send(URI uri, String accept) throws IOException {
        try {
            HttpResponse<InputStream> response = client.send(request(uri, accept), HttpResponse.BodyHandlers.ofInputStream());
            try {
                checkStatus(response.statusCode());
            } catch (IOException e) {
                response.body().close();
                throw e;
            }
            return response;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        }
    }

    private static void checkStatus(int status) throws IOException {
        if (status == 403 || status == 429) {
            throw new UpdateException(Kind.RATE_LIMITED, "HTTP " + status);
        }
        if (status != 200) {
            throw new UpdateException(Kind.BAD_RESPONSE, "HTTP " + status);
        }
    }
}
