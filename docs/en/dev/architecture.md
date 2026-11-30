# Architecture

The repository is a Gradle (Kotlin DSL) build with two modules, each a named JPMS module. Java 25, JavaFX, no DI framework, no FXML.

```
settings.gradle.kts, build.gradle.kts, gradle/libs.versions.toml (all versions), gradlew
core/   app.electrical.core  — pure domain; no JavaFX; no I/O except the JSON codec and local storage (NIO)
app/    app.electrical.app   — JavaFX UI; depends on core
```

## `core` packages (`app.electrical.core.*`)

| Package | Purpose |
|---|---|
| `model` | The immutable panel model: records (`Panel`, `PanelContent`, `Rail`, `Device`, `Ats`, `Accessory`, `TerminalBlock`, `Busbar`, `Wire`, `Endpoint` …), enums, `Limits` (every limit and unit constant, defined once) |
| `validation` | `PanelValidator`: returns a list of violations `(path, code, params)`; never throws for invalid user data |
| `shortcircuit` | `Connectivity`: the shared connection graph (union-find over terminals: wires, conducting poles, ATS by state, terminal blocks, busbars); `ShortCircuitChecker`: a pure function panel → short-circuit groups over that graph; `Energisation`: a pure function panel → set of energised wires (a wire whose node is in the same component as an input cable wire) — drives the wire casing in the editor and the PDF |
| `format` | `PanelCodec`: the JSON file format (the only place with Jackson) |
| `storage` | `PanelStore`: one file per panel, atomic writes, directory lock, trash state, import/export; `DataDirectory` |
| `geometry` | Drawing geometry in integer tenths of a millimetre (`PanelLayout`, `Terminals`) and the pure drawing primitives of the schematic (`SchematicArt`, `DeviceArt` …) shared by the screen and the PDF |
| `editor` | Editing commands (`Command` → new content), `EditorSession` (history), routing (`Routes`, `AutoRoute`), placement rules, busbar rules |
| `summary` | The text description / contents table of a panel |
| `pdf` | Paper, orientation, page geometry and file naming (no PDF library: it lives in `app`) |

`app.electrical.app.*`: `panels` (list, trash, name dialogs, `PanelsModel`), `editor` (schematic view, gestures, properties panel, add dialog), `export` (PDFBox), `settings` (themes, settings file), `i18n` (message bundles), `Background`, `Documentation` (the Help button / F1: the offline documentation from `java.home/docs`, opened in the system browser) and `ElectricalApp`.

`AppVersion` reads the `version.properties` resource (version and short commit) that Gradle generates at build time (`generateVersion`); the value is read once and cached. Without the resource, the main window shows no version line.

## Principles

- **Domain first.** Rules live in `core` as pure Java; `app` only calls them. `core` has no JavaFX dependency.
- **Immutable model, snapshot undo.** Every edit is a `Command` that maps a `PanelContent` to a new one (or a `Rejection`). `EditorSession` keeps `{label, before, after}` snapshots (at most 200); undo and redo just swap the content. Gestures preview with the pure `Command.apply` and commit one command on release, so a whole drag is one history step.
- **No nulls in the model**; optional edits use `Optional`/`OptionalInt` patch records (`ElementPatch` …).
- **Validation returns violations**, with stable codes and parameters (`shared/fixtures/violation-codes.json` in the monorepo).
- **Jackson only in `format`.** Model classes carry no annotations.
- **Plain JavaFX**, views per screen, state in small model classes with JavaFX properties, no DI.

## Threading

- All UI work is on the FX thread.
- `Background` is a single worker thread (`electrical-io`, daemon): storage operations and the validation / short-circuit analysis run there in request order, results return on the FX thread via `javafx.concurrent.Task`. On exit it lets queued work finish.
- PDF export runs on its own **non-daemon** thread (`electrical-pdf`), so quitting waits for a write in progress. Texts for the document are taken from the message bundle on the FX thread (`Messages.texts()`, an immutable snapshot) before the thread starts; the export thread never touches the UI.
- Reading the settings file at startup is the only small file read on the FX thread.

## Localisation and look

`ResourceBundle` per language (`messages_uk.properties` — the reference — and `messages_en.properties`), no hard-coded user-facing strings. Themes: AtlantaFX Primer light/dark with an accent set through CSS variables; icons: Ikonli Material Design Icons. Schematic colours come from `SchematicPalette` (light = the PDF palette).
