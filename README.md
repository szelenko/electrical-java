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
duplicate, move to trash, 30 per page, newest update first), trash (restore, rename, delete permanently
with confirmation) and a placeholder for the editor.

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
