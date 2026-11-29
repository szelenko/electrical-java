# Contributing: conventions

## Java

- Java 25: records for immutable model values, sealed interfaces for closed variants (wire endpoint kinds), pattern-matching `switch`, `var` where the type is obvious.
- The domain model is immutable; edits produce new instances. No setters, no nulls in the model; `Optional` only as a return type or in patch records.
- Validation returns violations `(path, code, params)` and never throws for invalid user data. Codes are stable: never renamed, only added.
- Units and limits are constants defined once in `core` (`Limits`); no magic numbers in UI code.
- Jackson annotations/types stay in the `format` package.
- No speculative abstractions: no DI framework, no plugin systems, no interfaces with a single implementation unless a test needs a seam.
- Style: standard Java conventions, 4-space indent, no wildcard imports, `final` classes for non-extensible types.

## Modules

`core` has no JavaFX dependency. The module descriptors (`module-info.java`) export only what is used. A new dependency must be self-contained (no external service or process), versioned only in `gradle/libs.versions.toml`, and its licence added to `app/src/packaging/legal/third-party/`.

## UI

Plain JavaFX in code (no FXML); views per screen; long work (file I/O, PDF) off the FX thread, UI updates on the FX thread only. **No hard-coded user-facing strings:** add a key to both `messages_uk.properties` (the reference) and `messages_en.properties`; `MessagesTest` checks that the bundles match. Use AtlantaFX theme variables and the project CSS, icons from Ikonli `mdi2`.

## Format changes

Every change of the file format bumps `formatVersion` (see [File format](file-format.md)) and updates the `PanelCodec` Javadoc.

## Tests and checks

New domain rules come with success and error tests; the format with round-trip tests; keep UI tests minimal. Run `./gradlew check` before every commit. Do not run the screenshot generator as a test: it has its own task.

## Documentation

User and developer documentation lives in `docs/` in both languages with the same page structure; Ukrainian is the reference. A change visible to users updates both language versions, and the screenshots are regenerated, not edited by hand. Build the site with `--strict` (see [Build](build.md)).

## Commits

Small, focused commits with a message that says what changed and why.
