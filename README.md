# electrical-java

Offline, self-contained desktop edition of the electrical panel (switchboard) builder.
No server, no network, no database service. The distribution bundles a trimmed JRE
(jlink) and is packaged with jpackage, so end users need no Java installed.

The product domain is defined in the main project (`panel-domain`); this edition keeps its own
JSON file format (top-level integer `formatVersion`): a stable panel `id` (UUID), no unknown
properties, no floating-point numbers (lengths in tenths of a mm; voltage in tenths, frequency and
cross-section in hundredths), and every format change bumps `formatVersion` (version 1 is still
unfrozen and changes in place). Besides the content a panel file carries its metadata: `createdAt`,
`updatedAt` and, only for a panel in the trash, `trashedAt` (UTC ISO-8601, whole seconds). Details:
`PanelCodec` Javadoc.

## Local storage

One `<panel id>.json` file per panel in the data directory (never the panel name; trash state lives in the
file's metadata, files are never moved). Writes are atomic (temp file + atomic move). The directory is
the system property `electrical.data.dir` if set, otherwise `$XDG_DATA_HOME/electrical` or
`~/.local/share/electrical` (Linux), `%APPDATA%\Electrical` (Windows),
`~/Library/Application Support/Electrical` (macOS). Panel names are unique among panels not in the
trash (trimmed, case-insensitive); a panel with violations is not saved, short circuits are saved with
a warning; files that cannot be read are listed as broken and never hide the other panels. The storage is
`app.electrical.core.storage.PanelStore` (pure Java NIO).

```bash
# to use another data directory:
JAVA_TOOL_OPTIONS=-Delectrical.data.dir=/tmp/electrical ./gradlew :app:run
```

## UI

Plain JavaFX with AtlantaFX (theme) and Ikonli Material Design Icons (`mdi2`); texts are in
`app/src/main/resources/app/electrical/app/i18n/messages_{uk,en}.properties` (`uk` is the reference and
the default; keys follow the web locale files). Delivered so far: panel list (create, open, rename,
duplicate, export, import, move to trash, 30 per page, newest update first), trash (restore, rename, delete
permanently with confirmation), the schematic view, the appearance menu and the language switch.

## Appearance and settings

The appearance menu (palette icon in the top bar) offers the web's 8 themes: mode light / dark / system
(follows the OS) x accent palette blue / green / orange / violet. They are AtlantaFX Primer light/dark with the
accent set through CSS variables (`settings/Appearance`); `Appearance.schematicPalette()` exposes the matching
schematic chrome colours (`core.geometry.SchematicPalette`, light = the PDF palette, dark = the web dark theme).
Theme, language and the add-element phase mode (1 or 3, for the editor's add dialog) are stored in
`settings.properties` in the data directory (atomic write); a missing or invalid file means the defaults.

## Exchanging panels

In the panel list, the export button of a row writes the panel to a chosen `.json` file (the own format,
exactly what the storage holds) and the Import button reads such a file as a new panel: it gets a new id if
its id is already in use, a name that is taken gets a suffix (`name (imported)`, `name (imported) 2`, ...), an
invalid name is refused, content with violations is imported and shown with its violations in the editor
(saving is refused until they are fixed). An unreadable file (not JSON, unknown or newer `formatVersion`)
is reported and nothing is stored. The files are not exchangeable with the online edition.

An exported panel is written as an active panel: if it was in the trash, the trash mark is cleared in the file
(the stored panel stays in the trash). Exports are written through a temp file and an atomic move; when the
`.json` extension has to be appended and that file exists, the user is asked before it is replaced. The suggested
file name comes from the panel name with the same sanitiser as the PDF name (`core.storage.FileNames`:
`/ \ : * ? " < > | %` and control characters become `_`, no trailing dots or spaces, no Windows device names,
at most 200 bytes of UTF-8).

## PDF export

The editor screen's "Export PDF" button writes the SAVED panel to a chosen `.pdf` file, generated locally off the
FX thread with Apache PDFBox (bundled): page 1 the schematic drawn as vectors from the same `Drawing` primitives
as the screen (always the light palette, short circuits marked with the halo), then the localised content table
pages, and a stamp on every page (panel name, date, short-circuit count, "page X of Y"). Paper A4/A3 and
orientation are chosen in the dialog (A3 is pre-selected when A4 would print below about 1:4; the size, the
scale and the suggestion come from the saved content). A saved panel that has validation errors is not exported
(the dialog explains why); short circuits are allowed and marked. The file is written through a temp file and an
atomic move (existing files are replaced only after a confirmation when the `.pdf` extension was appended); the
export thread is not a daemon, so quitting the application waits for a write in progress.

Texts are taken from the message bundle on the FX thread when the export starts (`Messages.texts()`, an immutable
snapshot), so the document is in one language and the export thread never touches the UI. Numbers follow the
language (Ukrainian `2,5 мм²`). Table cells are cut to 500 characters («…»), a row holds at most 10 cells, and a
row taller than a page is split between lines, never drawn past the margin.

Fonts: embedded Noto Sans regular and bold, plus small subsets of Noto Sans Math and Noto Sans Symbols 2 for the
symbols Noto Sans lacks (arrows such as →, ≤, ≈, ●); text is set run by run in the first font that has the
glyph. Limitation: a character that none of these fonts has (emoji, right-to-left and many other scripts) is
printed as `?`; control characters and line breaks in text become one space. Licences of the fonts (SIL OFL):
`app/src/main/resources/app/electrical/app/export/fonts/OFL.txt`.

## Packaging

```bash
./gradlew :app:jlink         # trimmed runtime image (bundled JRE) -> app/build/image
./gradlew :app:jpackage      # native installer for the host OS -> app/build/jpackage
```

The application name is "Electrical", vendor "Electrical"; the installer icons are in `app/src/packaging/icons`
(`electrical.svg` is the source, `electrical-512.png` and `electrical.ico` are generated from it with ImageMagick:
`convert -background none -density 384 electrical.svg -resize 512x512 electrical-512.png`); the window icons
(32, 64, 256 px) are class-path resources in `app/src/main/resources/app/electrical/app/icons`.
The launcher runs with `-XX:MaxRAMPercentage=50` (a big panel's undo history can take a few hundred MB) and
`--enable-native-access=javafx.graphics`. PDFBox needs `sun.misc.Unsafe`, so the image includes `jdk.unsupported`
(`mergedModule` in the `jlink` block; `:app:run` adds it with `--add-modules`).

### Third-party licences

`app/src/packaging/legal/third-party/` holds the licences and NOTICE files of everything bundled (PDFBox, FontBox,
Commons Logging, Jackson - Apache-2.0; JavaFX - GPLv2 with the Classpath Exception; AtlantaFX - MIT; Ikonli -
Apache-2.0; Noto fonts - SIL OFL); `THIRD-PARTY.txt` lists them with versions. The `jlink` task copies the folder
into the image as `legal/third-party/`, so it is also inside the jpackage output (`lib/runtime/legal`). Update
it when a dependency is added or upgraded.
The installer type follows the host OS (`app/build.gradle.kts`, `jpackage` block):

- Linux: `.deb` (needs `dpkg-deb` and `fakeroot`) - built and checked on Linux.
- Windows: `.msi` (needs the WiX Toolset) - configured, not built here.
- macOS: `.dmg` - configured, not built here; make an `.icns` with `iconutil` from the PNGs on the Mac and
  add `--icon` to the block.

## Requirements

- JDK 25 on the development machine (only for development; the Gradle Wrapper downloads Gradle).
- A display for `:app:run`.

## Commands

Run from this directory:

```bash
./gradlew build                          # compile + all tests + checks
./gradlew :core:test --tests '<Class>'   # targeted tests during development
./gradlew check                          # full verification (before a commit)
./gradlew :app:run                       # start the desktop app
./gradlew :app:jlink                     # self-contained runtime image -> app/build/image
./gradlew :app:jpackageImage             # app image with launcher -> app/build/jpackage
./gradlew :app:jpackage                  # native installer (needs the platform's packaging tools)
```

## Layout

```
settings.gradle.kts, build.gradle.kts, gradle/libs.versions.toml (all versions), gradlew
core/   pure domain, no JavaFX; JPMS module app.electrical.core
app/    JavaFX UI; JPMS module app.electrical.app, depends on core
```

Tests read the shared fixtures from `../shared/fixtures` (system property
`electrical.fixtures.dir`, set for `:core:test`).
