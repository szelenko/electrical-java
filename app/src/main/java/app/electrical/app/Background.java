package app.electrical.app;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javafx.concurrent.Task;

/**
 * Runs work off the FX thread ({@link Task}) and reports on the FX thread. One worker thread, so storage
 * operations run in the order they were requested.
 */
public final class Background {

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "electrical-io");
        thread.setDaemon(true);
        return thread;
    });

    /** Runs {@code work} on the worker thread; {@code onSuccess} or {@code onFailure} runs on the FX thread. */
    public <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onFailure) {
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.call();
            }
        };
        task.setOnSucceeded(e -> onSuccess.accept(task.getValue()));
        task.setOnFailed(e -> onFailure.accept(task.getException()));
        executor.execute(task);
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}
