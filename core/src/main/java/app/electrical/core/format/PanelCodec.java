package app.electrical.core.format;

import app.electrical.core.format.PanelFormatException.Kind;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.model.Text;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.json.JsonWriteFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;

/**
 * The panel file format: UTF-8 JSON with a top-level integer {@code formatVersion} (currently
 * {@value #FORMAT_VERSION}), the stable panel {@code id} (UUID), the panel {@code name}, the
 * metadata ({@code createdAt}, {@code updatedAt} and, only for a panel in the trash, {@code trashedAt}: UTC
 * ISO-8601 timestamps with whole-second precision) and the {@code content}.
 *
 * <p><b>Numbers.</b> The file holds no floating-point numbers: bend coordinates and rail spacing are integer
 * tenths of a millimetre, the cable voltage is integer tenths of a volt, frequency and cross-section integer
 * hundredths (see {@code Limits}). Decimals, exponents, non-finite and out-of-range numbers are rejected when
 * reading; conversion to and from decimals happens only at the codec/UI edge.
 *
 * <p><b>Reading</b> checks the structure only (types, required fields, no unknown properties, known enum
 * values, no unpaired surrogates in strings except the name, which {@code PanelValidator} reports);
 * domain rules are checked by {@code PanelValidator}. A missing, invalid or older {@code formatVersion} is
 * {@link PanelFormatException.Kind#UNSUPPORTED_VERSION}, a greater one
 * {@link PanelFormatException.Kind#NEWER_VERSION}; nothing is ever loaded on a best-effort basis. Older
 * versions will go through a single migration hook when version 2 exists.
 *
 * <p><b>Format version 1 is frozen.</b> It is the exchange format with the web edition: the web edition exports and
 * imports exactly this envelope (it writes no {@code trashedAt}; its timestamps are UTC with whole seconds and a
 * {@code Z}). The file is never changed in place any more.
 *
 * <p><b>Versioning rule: every change of the format (a field added, removed, renamed or re-scaled, a changed
 * meaning) bumps {@link #FORMAT_VERSION}</b> (also a change the web edition has to follow), because the reader rejects unknown properties and a file of the
 * old version must never be misread by the new one (or the other way round).
 *
 * <p><b>Writing</b> encodes UTF-8 and never replaces characters silently: a string with an unpaired surrogate
 * (only possible in a name that {@code PanelValidator} already reported as {@code name.invalid_encoding}) makes
 * writing fail with an {@link IllegalArgumentException}. Panels with violations are not saved.
 */
public final class PanelCodec {

    public static final int FORMAT_VERSION = 1;

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            // write a valid surrogate pair as one 4-byte UTF-8 character, not as two \\u escapes
            .enable(JsonWriteFeature.COMBINE_UNICODE_SURROGATES_IN_UTF8)
            .build();

    private PanelCodec() {
    }

    /** Reads a panel from a JSON document. */
    public static StoredPanel read(String json) throws PanelFormatException {
        try {
            return convert(MAPPER.readTree(json));
        } catch (JsonProcessingException e) {
            throw malformed(e);
        }
    }

    /** Reads a panel from a UTF-8 stream (not closed). */
    public static StoredPanel read(InputStream in) throws IOException, PanelFormatException {
        try {
            return convert(MAPPER.readTree(in));
        } catch (JsonProcessingException e) {
            throw malformed(e);
        }
    }

    /**
     * The panel as a pretty-printed JSON document.
     *
     * @throws IllegalArgumentException if a string cannot be encoded as UTF-8 (an unpaired surrogate)
     */
    public static String write(StoredPanel panel) {
        return new String(bytes(panel), StandardCharsets.UTF_8);
    }

    /**
     * Writes the panel as UTF-8 JSON (the stream is not closed); nothing is written when it fails.
     *
     * @throws IllegalArgumentException if a string cannot be encoded as UTF-8 (an unpaired surrogate)
     */
    public static void write(StoredPanel panel, OutputStream out) throws IOException {
        out.write(bytes(panel));
    }

    /** UTF-8 bytes from Jackson's UTF-8 generator; strings it could not encode are refused first, never replaced. */
    private static byte[] bytes(StoredPanel panel) {
        JsonNode tree = tree(panel);
        rejectUnpairedSurrogates(tree);
        try {
            return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsBytes(tree);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("The panel cannot be encoded as UTF-8: " + e.getOriginalMessage(), e);
        }
    }

    /** Jackson would escape a lone surrogate; such a file would not be readable again, so it is refused. */
    private static void rejectUnpairedSurrogates(JsonNode node) {
        if (node.isTextual() && Text.hasUnpairedSurrogate(node.textValue())) {
            throw new IllegalArgumentException("The panel cannot be encoded as UTF-8: a string has an unpaired surrogate");
        }
        node.forEach(PanelCodec::rejectUnpairedSurrogates);
    }

    private static JsonNode tree(StoredPanel panel) {
        return PanelWriter.panel(FORMAT_VERSION, panel);
    }

    private static StoredPanel convert(JsonNode root) throws PanelFormatException {
        if (root == null || root.isMissingNode()) {
            throw new PanelFormatException(Kind.MALFORMED_JSON, "The document is empty.");
        }
        if (!root.isObject()) {
            throw new PanelFormatException(Kind.INVALID_STRUCTURE, "$: must be an object");
        }
        JsonNode version = root.get("formatVersion");
        if (version == null || version.isNull()) {
            throw new PanelFormatException(Kind.UNSUPPORTED_VERSION, "The file has no formatVersion.");
        }
        if (!version.isIntegralNumber()) {
            throw new PanelFormatException(Kind.UNSUPPORTED_VERSION,
                    "formatVersion must be an integer, was " + version + ".");
        }
        BigInteger number = version.bigIntegerValue();
        if (number.compareTo(BigInteger.valueOf(FORMAT_VERSION)) > 0) {
            throw new PanelFormatException(Kind.NEWER_VERSION, "The file was created by a newer version of the "
                    + "application (formatVersion " + number + ", this build reads " + FORMAT_VERSION + ").");
        }
        if (number.intValue() != FORMAT_VERSION) {
            throw new PanelFormatException(Kind.UNSUPPORTED_VERSION,
                    "Unsupported formatVersion " + number + " (this build reads " + FORMAT_VERSION + ").");
        }
        try {
            return PanelReader.panel(new JsonNodes(root, "$"));
        } catch (JsonNodes.StructureException e) {
            throw new PanelFormatException(Kind.INVALID_STRUCTURE, e.getMessage(), e);
        }
    }

    private static PanelFormatException malformed(JsonProcessingException e) {
        return new PanelFormatException(Kind.MALFORMED_JSON, "Malformed JSON: " + e.getOriginalMessage(), e);
    }
}
