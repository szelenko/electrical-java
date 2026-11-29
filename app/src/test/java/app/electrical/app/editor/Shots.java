package app.electrical.app.editor;

import static javafx.scene.paint.Color.TRANSPARENT;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.transform.Transform;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import org.testfx.util.WaitForAsyncUtils;

/** Screenshot helpers: node snapshots (optionally zoomed), cropping, numbered callouts and small PNG files. */
final class Shots {

    /** A numbered marker; (x, y) is the centre in scene coordinates (not zoomed). */
    record Callout(int number, double x, double y) {
    }

    /** A rectangle in scene coordinates. */
    record Area(double x, double y, double width, double height) {
        static Area of(Node node) {
            Bounds b = node.localToScene(node.getBoundsInLocal());
            return new Area(b.getMinX(), b.getMinY(), b.getWidth(), b.getHeight());
        }

        Area grow(double margin) {
            return new Area(x - margin, y - margin, width + 2 * margin, height + 2 * margin);
        }

        Area union(Area o) {
            double x1 = Math.min(x, o.x);
            double y1 = Math.min(y, o.y);
            double x2 = Math.max(x + width, o.x + o.width);
            double y2 = Math.max(y + height, o.y + o.height);
            return new Area(x1, y1, x2 - x1, y2 - y1);
        }
    }

    private Shots() {
    }

    /**
     * A snapshot of the node (and what it contains) at the given zoom, taken on the FX thread. The version line of the
     * main window is hidden meanwhile: it changes with every commit and would change every image with it.
     */
    static BufferedImage snapshot(Node node, double zoom) {
        try {
            Callable<BufferedImage> task = () -> {
                SnapshotParameters params = new SnapshotParameters();
                params.setFill(TRANSPARENT);
                params.setTransform(Transform.scale(zoom, zoom));
                Node versionLine = node.lookup("#versionLine");
                if (versionLine != null) {
                    versionLine.setVisible(false);
                }
                WritableImage image;
                try {
                    image = node.snapshot(params, null);
                } finally {
                    if (versionLine != null) {
                        versionLine.setVisible(true);
                    }
                }
                int w = (int) image.getWidth();
                int h = (int) image.getHeight();
                int[] pixels = new int[w * h];
                image.getPixelReader().getPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), pixels, 0, w);
                BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                out.setRGB(0, 0, w, h, pixels, 0, w);
                return out;
            };
            return WaitForAsyncUtils.asyncFx(task).get();
        } catch (Exception e) {
            throw new IllegalStateException("Snapshot failed", e);
        }
    }

    /** The part of a zoomed full-window snapshot that covers {@code area} (scene coordinates). */
    static BufferedImage crop(BufferedImage window, double zoom, Area area) {
        int x = clamp((int) Math.floor(area.x() * zoom), 0, window.getWidth() - 1);
        int y = clamp((int) Math.floor(area.y() * zoom), 0, window.getHeight() - 1);
        int w = clamp((int) Math.ceil(area.width() * zoom), 1, window.getWidth() - x);
        int h = clamp((int) Math.ceil(area.height() * zoom), 1, window.getHeight() - y);
        BufferedImage copy = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = copy.createGraphics();
        g.drawImage(window.getSubimage(x, y, w, h), 0, 0, null);
        g.dispose();
        return copy;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    /** Draws numbered callouts; coordinates are scene coordinates minus {@code origin}, times {@code zoom}. */
    static BufferedImage callouts(BufferedImage image, double zoom, Area origin, List<Callout> markers) {
        BufferedImage out = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(image, 0, 0, null);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int radius = (int) Math.round(11 * Math.max(1, zoom));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, (int) Math.round(radius * 1.15)));
        FontMetrics metrics = g.getFontMetrics();
        for (Callout marker : markers) {
            int cx = (int) Math.round((marker.x() - origin.x()) * zoom);
            int cy = (int) Math.round((marker.y() - origin.y()) * zoom);
            g.setColor(Color.WHITE);
            g.fillOval(cx - radius - 2, cy - radius - 2, 2 * radius + 4, 2 * radius + 4);
            g.setColor(new Color(0xD9480F));
            g.fillOval(cx - radius, cy - radius, 2 * radius, 2 * radius);
            g.setColor(Color.WHITE);
            String text = Integer.toString(marker.number());
            g.drawString(text, cx - metrics.stringWidth(text) / 2, cy + (metrics.getAscent() - metrics.getDescent()) / 2);
        }
        g.dispose();
        return out;
    }

    /** Target size of one screenshot: larger files are reduced to a palette. */
    private static final long TARGET_BYTES = 300_000;

    /**
     * Writes the image as a PNG with maximum deflate compression: a palette image when it has at most 256 colours,
     * otherwise true colour (no alpha), reduced to a palette only when the file would exceed {@link #TARGET_BYTES}.
     */
    static long write(BufferedImage image, Path file) throws IOException {
        Files.createDirectories(file.getParent());
        int w = image.getWidth();
        int h = image.getHeight();
        int[] pixels = image.getRGB(0, 0, w, h, null, 0, w);
        long colours = Arrays.stream(pixels).map(p -> p & 0xFFFFFF).distinct().limit(257).count();
        if (colours <= 256) {
            return png(palette(pixels, w, h, false), file);
        }
        long size = png(image, file);
        return size <= TARGET_BYTES ? size : png(palette(pixels, w, h, true), file);
    }

    private static long png(BufferedImage image, Path file) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("png").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        if (param.canWriteCompressed()) {
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0f);
        }
        try (OutputStream stream = Files.newOutputStream(file);
                ImageOutputStream out = ImageIO.createImageOutputStream(stream)) {
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return Files.size(file);
    }

    /** A palette image of the pixels: exact, or (reduce) with the colours merged to 5 bits per channel and the 256 most used kept. */
    private static BufferedImage palette(int[] source, int w, int h, boolean reduce) {
        int[] pixels = source.clone();
        Map<Integer, Integer> counts = new HashMap<>();
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = reduce ? quantise(pixels[i], 3) : pixels[i] & 0xFFFFFF;
            counts.merge(pixels[i], 1, Integer::sum);
        }
        int[] palette = counts.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(256)
                .mapToInt(Map.Entry::getKey).toArray();
        byte[] r = new byte[palette.length];
        byte[] g = new byte[palette.length];
        byte[] b = new byte[palette.length];
        Map<Integer, Integer> index = new HashMap<>();
        for (int i = 0; i < palette.length; i++) {
            r[i] = (byte) (palette[i] >> 16);
            g[i] = (byte) (palette[i] >> 8);
            b[i] = (byte) palette[i];
            index.put(palette[i], i);
        }
        IndexColorModel model = new IndexColorModel(8, palette.length, r, g, b);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_INDEXED, model);
        byte[] data = ((java.awt.image.DataBufferByte) out.getRaster().getDataBuffer()).getData();
        Map<Integer, Integer> nearestCache = new HashMap<>();
        for (int i = 0; i < pixels.length; i++) {
            Integer found = index.get(pixels[i]);
            if (found == null) {
                found = nearestCache.computeIfAbsent(pixels[i], c -> nearest(palette, c));
            }
            data[i] = (byte) (int) found;
        }
        return out;
    }

    private static int quantise(int rgb, int dropBits) {
        int mask = 0xFF & (0xFF << dropBits);
        int half = (1 << dropBits) / 2;
        int r = Math.min(255, ((rgb >> 16 & 0xFF) & mask) + half);
        int g = Math.min(255, ((rgb >> 8 & 0xFF) & mask) + half);
        int b = Math.min(255, ((rgb & 0xFF) & mask) + half);
        return r << 16 | g << 8 | b;
    }

    private static int nearest(int[] palette, int rgb) {
        int best = 0;
        long bestDistance = Long.MAX_VALUE;
        for (int i = 0; i < palette.length; i++) {
            long dr = (palette[i] >> 16 & 0xFF) - (rgb >> 16 & 0xFF);
            long dg = (palette[i] >> 8 & 0xFF) - (rgb >> 8 & 0xFF);
            long db = (palette[i] & 0xFF) - (rgb & 0xFF);
            long d = dr * dr + dg * dg + db * db;
            if (d < bestDistance) {
                bestDistance = d;
                best = i;
            }
        }
        return best;
    }
}
