package app.electrical.core.pdf;

import app.electrical.core.storage.FileNames;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/** The download name {@code <panel name>_<dd-mm-yyyy_HH-mm>.pdf} (the web backend names the file the same way). */
public final class PdfFileName {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("dd-MM-yyyy_HH-mm");

    private PdfFileName() {
    }

    /** The panel name is made file-name safe by {@link FileNames#sanitise}. */
    public static String of(String panelName, ZonedDateTime now) {
        return FileNames.sanitise(panelName) + "_" + STAMP.format(now) + ".pdf";
    }
}
