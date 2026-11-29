# Packaging

Self-contained distribution: a trimmed JRE (`jlink`) bundled with the application, packaged with `jpackage` or by the cross-build tasks. End users need no Java.

```bash
./gradlew :app:jlink         # trimmed runtime image (bundled JRE) -> app/build/image
./gradlew :app:jpackageImage # app image with launcher -> app/build/jpackage
./gradlew :app:jpackage      # native installer for the host OS -> app/build/jpackage
./gradlew :app:dist          # .deb + AppImage + Windows setup -> app/build/dist
```

The application name and vendor are "Electrical"; installer icons are in `app/src/packaging/icons`. The launcher runs with `-XX:MaxRAMPercentage=50` (the undo history of a big panel is large) and `--enable-native-access=javafx.graphics`. PDFBox needs `sun.misc.Unsafe`, so the image includes `jdk.unsupported` (`mergedModule` in the `jlink` block; `:app:run` adds it with `--add-modules`).

## Host installer type

`jpackage` follows the host OS: Linux `.deb` (needs `dpkg-deb` and `fakeroot`; built and verified), Windows `.msi` (needs the WiX Toolset; configured only), macOS `.dmg` (configured only; add an `.icns` made with `iconutil` on the Mac).

## Distribution from a Linux host (`:app:dist`)

```bash
./gradlew :app:dist              # everything below, plus the .deb copied into app/build/dist
./gradlew :app:appImage          # app/build/dist/Electrical-<version>-x86_64.AppImage
./gradlew :app:windowsInstaller  # app/build/dist/Electrical-Setup-<version>.exe
./gradlew :app:windowsRuntime    # only the cross-linked Windows runtime -> app/build/windows/runtime
./gradlew :app:linuxRuntime      # only the cross-linked Linux runtime of the AppImage
```

It needs **network** on the first run (downloads are streamed to `.part`, hashed, compared with the pinned SHA-256 and only then moved into `app/build/downloads`; a mismatch deletes the partial file) and a **running Docker daemon**. `makensis` and `appimagetool` run in throwaway containers of a small local image (`app/src/packaging/docker/Dockerfile`: a pinned Debian base + `nsis` + `file`, built once by `:app:packagingDockerImage`); the containers have no network, run as the invoking user, see the project read-only and write only `app/build/dist`.

## Offline documentation

`:app:offlineDocs` builds a second copy of the MkDocs site for `file://` into `app/build/offline-docs`: `mkdocs-offline.yml` (inherits `mkdocs.yml`) switches off directory URLs, the web font and the site URL, ships the `iframe-worker` shim locally (`app/src/packaging/docs/overrides`; the `offline` plugin would load it from unpkg.com) and the environment variable `OFFLINE=true` enables Material's `offline` plugin (inlined search index). The GitHub Pages build is unchanged (the plugin is disabled by default). The build runs in a throwaway container of a small local image (`app/src/packaging/docs/Dockerfile`: the pinned `python:3.13-slim` + `docs/requirements.txt`, built once by `:app:docsDockerImage`) **without network**, as the invoking user, with the project read-only; it needs a running Docker daemon and is **not part of `check`**.

The result is copied into every runtime image as **`docs/`** — the application finds it as `java.home/docs`:

| Distribution | Location of the documentation |
|---|---|
| `:app:jlink` image | `app/build/image/docs` |
| `.deb` (jpackage) | `/opt/electrical/lib/runtime/docs` |
| AppImage | `runtime/docs` inside the AppImage |
| Windows setup | `%LOCALAPPDATA%\Programs\Electrical\runtime\docs` (removed with the runtime on update and uninstall) |

**Opening on Linux.** `Documentation` copies the docs (from `java.home/docs`, or from `electrical.docs.dir` in development, so both behave alike) to `~/Electrical/docs/<app version>/` on the `Background` worker, then opens the copy: snap/Flatpak browsers cannot read `/opt`, and the AppImage mount is gone after exit. The copy goes to a temporary folder next to the target and is renamed atomically; the marker `.copied-from` holds `version:mtime of index.html`, so a new build of the same version is copied again; other folders under `~/Electrical/docs` are removed. Windows and macOS open the installed files directly (`toASCIIString` URI).

The copied site leaves out source maps and the lunr language packs (the search index is English only). Its third-party licences (Material for MkDocs, lunr, escape-html, iframe-worker, Font Awesome icons) are in `legal/third-party`. The offline build has two guards: the vendored `iframe-worker` shim is checked against `docs-iframe-shim-sha256`, and the result is scanned so that no script, style, image or CSS `url()` loads from the network and the repository-facts component is gone (`partials/source.html` override). The build image installs `app/src/packaging/docs/requirements.lock` (all transitive versions, `pip freeze`; regenerate it when `docs/requirements.txt` changes).

`:app:jlink`, the cross-linked runtimes and therefore `:app:jpackage` and `:app:dist` depend on `:app:offlineDocs`. For `:app:run` the system property `electrical.docs.dir` is set to `app/build/offline-docs` when that folder exists (run `:app:offlineDocs` once); without it the Help button shows the "documentation not found" message with the path.

## Pins

All pins — library versions, the documentation image digest, Temurin and JavaFX jmods checksums, `appimagetool` and the AppImage runtime, the Docker base image digest — live in `gradle/libs.versions.toml`. Both cross-linked runtimes are made by the host's `jlink` from the Eclipse Temurin **jmods of the target platform** plus the Gluon JavaFX jmods. **The jmods must be exactly the host JDK's version** (`temurin-jmods-version`): the build fails early with a message otherwise. When the host JDK is updated, update `temurin-jmods-version` and the two `temurin-jmods-*-sha256` pins together.

## Windows setup

NSIS (`app/src/packaging/windows/electrical.nsi`): a per-user install (no administrator rights) into `%LOCALAPPDATA%\Programs\Electrical`, a Start menu entry, an optional desktop shortcut, an uninstaller in "Apps", a licence page (the Electrical licence first, then the third-party notices), Ukrainian and English UI, a 32-bit refusal and a running-application guard. The user's panels in `%APPDATA%\Electrical` are never removed. **The installer is not signed** (SmartScreen warning); signing needs a code-signing certificate and is not set up. Real behaviour (install, shortcuts, uninstall) has to be tried on a Windows machine — the Linux host checks the output only structurally.

## AppImage

Portable across Linux distributions: its runtime is built from the Temurin **Linux** jmods (bundling libjpeg, lcms, freetype, harfbuzz), not from the build host's distribution JDK. `AppRun` is a shell script that runs `runtime/bin/java` with the module launch arguments. Requirements of the target: x86-64, glibc 2.17+, X11/XWayland, the GTK 3 stack, FUSE 2 (or `--appimage-extract-and-run`).

## Third-party licences

`app/src/packaging/legal/third-party/` holds the licences and NOTICE files of everything bundled (PDFBox, FontBox, Commons Logging, Jackson — Apache-2.0; JavaFX — GPLv2 with the Classpath Exception; AtlantaFX — MIT; Ikonli — Apache-2.0; Noto fonts — SIL OFL); `THIRD-PARTY.txt` lists them with versions. The `jlink` task and the cross-linked runtimes (Windows, Linux) copy the folder into the image as `legal/` and add `LICENSE.txt` (the Electrical licence) there. **Update it whenever a dependency is added or upgraded.**
