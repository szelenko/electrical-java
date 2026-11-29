# Build, run, tests

## Requirements

- **JDK 25** on the development machine (only for development). The Gradle Wrapper downloads Gradle itself — never install Gradle separately, always use `./gradlew`.
- A display for `:app:run`.

## Commands

Run from the repository root:

```bash
./gradlew build                          # compile + all tests + checks
./gradlew :core:test --tests '<Class>'   # targeted tests during development
./gradlew check                          # full verification (before a commit)
./gradlew :app:run                       # start the desktop app
./gradlew :app:screenshots               # regenerate the documentation screenshots
```

To run the application against another data directory:

```bash
JAVA_TOOL_OPTIONS=-Delectrical.data.dir=/tmp/electrical ./gradlew :app:run
```

## Versions

All versions (libraries, plugins and the packaging pins) live only in `gradle/libs.versions.toml`. The toolchain is Java 25. Libraries bundled into the application: JavaFX, AtlantaFX, Ikonli, Jackson, Apache PDFBox (with the embedded Noto fonts).

## Tests

JUnit 5 + AssertJ.

- `core`: domain rules with success and error cases, JSON format round trips and strictness, storage, geometry, and the **shared short-circuit cases**. The tests read the fixtures from `../shared/fixtures` (system property `electrical.fixtures.dir`, set for `:core:test`) through a **test-only** adapter that converts the web edition's `content` JSON into the Java model. Fixtures are read-only for this repository: in a standalone clone without that folder the two fixture-based test classes (`SharedCasesTest`, `ViolationContractTest`) cannot run.
- `app`: headless UI smoke tests with TestFX + Monocle (software pipeline `prism.order=sw`, no display needed) and a canvas-gesture test.

During development run only the tests related to your change; run `./gradlew check` once before a commit.

## Documentation screenshots

`./gradlew :app:screenshots` runs the screenshot generator (`app/src/test/java/app/electrical/app/editor/Screenshots*.java`): the real application, headless, a fixed 1440 × 900 window, a **temporary data directory** (never the real one) seeded with a demo panel built programmatically (`DemoPanel`). It writes `docs/images/{uk,en}/*.png` (palette PNGs, each well under 300 KB). The generator is tagged `screenshots`: it is excluded from `test` and therefore from `check`. Run it after a visible UI change and commit the changed images.

## Documentation site

The site is MkDocs Material with `mkdocs-static-i18n` (`docs/uk/…` is the reference language, `docs/en/…` the translation; the same file names in both). Build it without installing anything on the host:

```bash
docker run --rm -v "$PWD":/work -w /work python:3.13-slim sh -c \
  "pip install -r docs/requirements.txt && mkdocs build --strict --site-dir /tmp/site"
```

The offline copy for the application (`:app:offlineDocs`, also in Docker) is described in [Packaging](packaging.md#offline-documentation).

`strict` turns warnings (broken links, missing images) into errors. On a push to `main` that touches `docs/**`, `mkdocs.yml` or the workflow, GitHub Actions builds the site with the pinned versions of `docs/requirements.txt` and deploys it to GitHub Pages (`actions/upload-pages-artifact` + `actions/deploy-pages`). In the repository settings, Pages must use the source "GitHub Actions".
