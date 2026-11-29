package app.electrical.core.summary;

/** Message lookup: {@code namedArgs} are name/value pairs replacing {@code {name}}; a numeric {@code n} selects the plural form. */
@FunctionalInterface
public interface Translate {

    String get(String key, Object... namedArgs);
}
