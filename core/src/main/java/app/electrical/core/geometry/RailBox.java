package app.electrical.core.geometry;

/** A DIN rail strip; {@code cy} is the rail centre line. */
public record RailBox(String id, int index, int cy, int x, int y, int w, int h) {
}
