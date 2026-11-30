# Releasing

1. **Make sure `main` is green.** `./gradlew check` passes; the changelog of the change is in the commit messages.
2. **Bump the version** in the root `build.gradle.kts` (`version = "…"` in the `subprojects` block). Use a non-zero major (`jpackage` on macOS rejects `0.x`). The version goes into the installer file names, the AppImage and the `.deb`.
3. **Build the distribution** on a Linux host with network and a running Docker daemon: `./gradlew :app:dist` (it builds the offline documentation first, see [Packaging](packaging.md#offline-documentation)). The files appear in `app/build/dist`: the `.deb`, the AppImage, `Electrical-Setup-<version>.exe` and `SHA256SUMS.txt`. Run `:app:dist` without `-x` options so that all three files are fresh and listed in `SHA256SUMS.txt`.
4. **Smoke-test.** Run the AppImage (the window must open; use a throw-away data directory via `JAVA_TOOL_OPTIONS=-Delectrical.data.dir=/tmp/e`). The Windows setup can only be checked structurally on Linux — try the install, shortcuts and uninstall on a Windows machine when you can.
5. **Commit and tag**, push the commit and the tag. The tag must equal `v<project.version>` exactly (`git tag v<version>`, with `<version>` the `version` of `build.gradle.kts`): the updater compares the tag with the running version.
6. **Publish a GitHub release** for the tag and attach the four files, with the GitHub CLI:

   ```bash
   gh release create v<version> app/build/dist/* --title "v<version>" --notes "<what changed>"
   ```

   or through the Releases page of the repository. Never publish a draft or a pre-release: the updater ignores them. A hotfix for an **older line** (say `v1.2.1` while `1.3.0` is current) must not become the "latest" release, or the installed `1.3.0` would see an older "latest" and everyone else would stop being offered `1.3.0`: publish it with `gh release create v<version> app/build/dist/* --latest=false …`.
7. **Documentation** is deployed by the Pages workflow on a push that touches `docs/**`; if the UI changed, regenerate the screenshots first (`./gradlew :app:screenshots`) and update the installation page when file names or requirements change.

## The updater contract

The application checks `https://api.github.com/repos/szelenko/electrical-java/releases/latest` (see [Architecture](architecture.md#update-check)) and depends on the release looking exactly like this:

- The tag is `v<version>` with `<version>` = `major.minor.patch` (the `version` in `build.gradle.kts`), for example `v1.3.0`. A tag in any other form is ignored by the updater.
- The release is **published**: not a draft and not a pre-release (the "latest" release of GitHub never is a draft or pre-release, and the updater ignores both anyway). Only the newest release of the newest line is "latest" (`--latest=false` for older lines).
- It carries exactly these files, named exactly like this (the names are built from the version and are what `:app:dist` produces):
  - `electrical_<version>_amd64.deb` (Debian package, installed under `/opt/electrical`);
  - `Electrical-<version>-x86_64.AppImage`;
  - `Electrical-Setup-<version>.exe`;
  - `SHA256SUMS.txt` (`sha256sum` format, one line per file above; every download is verified against it).
- The files are downloaded only from `https://github.com/szelenko/electrical-java/releases/download/` (other asset URLs are ignored), at most 512 MiB each; `:app:dist` fails when one of the three file names above or `SHA256SUMS.txt` is missing.
- The release notes (the body) are shown to the user as plain text.

If a file is missing, that installation type is only told about the new version and sent to the release page. Renaming a file or the tag scheme breaks updating of the installed copies: change the updater first and keep the old names for one release.

When a dependency changed, update `app/src/packaging/legal/third-party/` and `THIRD-PARTY.txt` before building. Changing the host JDK also needs the Temurin jmods pins updated (see [Packaging](packaging.md)).
