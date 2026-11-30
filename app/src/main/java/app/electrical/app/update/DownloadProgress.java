package app.electrical.app.update;

/** Receives the progress of a download and tells it to stop. Called on the downloading thread. */
public interface DownloadProgress {

    /** A progress that ignores updates and never cancels. */
    DownloadProgress NONE = new DownloadProgress() {
        @Override
        public void update(long done, long total) {
        }

        @Override
        public boolean cancelled() {
            return false;
        }
    };

    /** {@code done} bytes received of {@code total} (-1 when unknown). */
    void update(long done, long total);

    boolean cancelled();
}
