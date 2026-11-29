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

### Distribution from a Linux host (`:app:dist`)

```bash
./gradlew :app:dist              # everything below, plus the current-version .deb copied into app/build/dist
./gradlew :app:appImage          # app/build/dist/Electrical-<version>-x86_64.AppImage
./gradlew :app:windowsInstaller  # app/build/dist/Electrical-Setup-<version>.exe
./gradlew :app:windowsRuntime    # only the cross-linked Windows runtime -> app/build/windows/runtime
./gradlew :app:linuxRuntime      # only the cross-linked Linux runtime of the AppImage -> app/build/linux/runtime
```

Needs **network** (first run; downloads are streamed to `.part`, hashed, compared with the pinned SHA-256 and only
then moved into `app/build/downloads`; a mismatch deletes the partial file) and a **running Docker daemon**
(`sudo systemctl start docker`). `makensis` and `appimagetool` run in throwaway containers of a small local image
(`app/src/packaging/docker/Dockerfile`: the pinned Debian base `packaging-image` + `nsis` + `file`; built once by
`:app:packagingDockerImage` and tagged `electrical-packaging:<hash of Dockerfile and base>`). The containers have no
network, run as the invoking user, see the project read-only and can write only `app/build/dist`. Nothing else is
installed on the host besides JDK 25. All pins (versions, checksums, image digest) live in `gradle/libs.versions.toml`.

Both cross-linked runtimes (`windowsRuntime`, `linuxRuntime`) are made by the host's `jlink` from the Eclipse Temurin
**jmods** of the target platform plus the Gluon JavaFX jmods, with the same module set as the Linux jlink image
(`app.electrical.app`, `jdk.unsupported`, `java.sql`, `jdk.jfr`), the same jlink options and the same legal files.
The jmods must be exactly the host JDK's version (currently 25.0.5.1+2): the build fails early, before downloading,
with a message when the host JDK differs; update `temurin-jmods-*` together with the host JDK.

- **Windows.** `windowsInstaller` packs the runtime with NSIS (`app/src/packaging/windows/electrical.nsi`):
  per-user install (no administrator rights) into `%LOCALAPPDATA%\Programs\Electrical` (an update goes to the
  installed folder), Start menu entry, optional desktop shortcut (both start `runtime\bin\javaw.exe` with the module
  launch arguments and the icon), uninstaller listed in "Apps" (HKCU, with the estimated size), licence page with the
  third-party notices, Ukrainian and English installer (chosen by the OS language). 32-bit Windows is refused with a
  message; installing or uninstalling while Electrical runs (jvm.dll is locked) asks to close it (Retry / Cancel).
  The user's panels in `%APPDATA%\Electrical` are never removed by the uninstaller.
  **The installer is not signed**: Windows SmartScreen shows "Windows protected your PC" - choose "More info" and
  "Run anyway". Signing needs a code-signing certificate and is not set up.
- **AppImage.** Portable across Linux distributions: its runtime is built from the Temurin **Linux** jmods (which
  bundle libjpeg, lcms, freetype and harfbuzz), not from the build host's distribution JDK. `appDir` assembles
  `runtime/`, `AppRun` (a shell script that execs `runtime/bin/java` with the module launch arguments), the desktop
  entry (`StartupWMClass=app.electrical.app.ElectricalApp`, the JavaFX default WM_CLASS) and the icon;
  `appimagetool` (pinned release and runtime file) squashes it. Minimum requirements of the target machine: x86-64,
  glibc 2.17 or newer (the highest symbol version the runtime needs), an X11 or XWayland session and the GTK 3 stack
  that JavaFX loads (`libgtk-3`, `libgdk-3`, `libX11`, `libXtst`, `libXxf86vm`, `libGL`, `libasound`, `libfontconfig`,
  `libfreetype`, pango, cairo, atk, glib) - present on any desktop distribution; FUSE 2 to run the AppImage directly
  (or `./Electrical-<version>-x86_64.AppImage --appimage-extract-and-run`).

How to test: run the AppImage on Linux (it must open the window; panels are stored in
`~/.local/share/electrical`, or set `-Delectrical.data.dir` via `JAVA_TOOL_OPTIONS`); on Linux check the Windows
output structurally (`app/build/windows/runtime/release`, `bin/javaw.exe`; `7z l` of the setup lists its files);
real behaviour of the setup (install, shortcuts, uninstall, running-app guard, SmartScreen) must be tried on a
Windows machine - it is not exercised on the Linux build host.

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
./gradlew :app:dist                      # .deb + AppImage + Windows setup -> app/build/dist
```

## Layout

```
settings.gradle.kts, build.gradle.kts, gradle/libs.versions.toml (all versions), gradlew
core/   pure domain, no JavaFX; JPMS module app.electrical.core
app/    JavaFX UI; JPMS module app.electrical.app, depends on core
```

Tests read the shared fixtures from `../shared/fixtures` (system property
`electrical.fixtures.dir`, set for `:core:test`).
