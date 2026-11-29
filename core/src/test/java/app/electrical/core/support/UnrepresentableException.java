package app.electrical.core.support;

/** The online content has a shape the Java model cannot hold (reported by {@link OnlineContentAdapter}). */
public final class UnrepresentableException extends Exception {

    private static final long serialVersionUID = 1L;

    public UnrepresentableException(String reason) {
        super(reason);
    }
}
