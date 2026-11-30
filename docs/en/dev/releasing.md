# Releasing

1. **Make sure `main` is green.** `./gradlew check` passes; the changelog of the change is in the commit messages.
2. **Bump the version** in the root `build.gradle.kts` (`version = "…"` in the `subprojects` block). Use a non-zero major (`jpackage` on macOS rejects `0.x`). The version goes into the installer file names, the AppImage and the `.deb`.
3. **Build the distribution** on a Linux host with network and a running Docker daemon: `./gradlew :app:dist` (it builds the offline documentation first, see [Packaging](packaging.md#offline-documentation)). The files appear in `app/build/dist`: the `.deb`, the AppImage, `Electrical-Setup-<version>.exe` and `SHA256SUMS.txt`. Run `:app:dist` without `-x` options so that all three files are fresh and listed in `SHA256SUMS.txt`.
4. **Smoke-test.** Run the AppImage (the window must open; use a throw-away data directory via `JAVA_TOOL_OPTIONS=-Delectrical.data.dir=/tmp/e`). The Windows setup can only be checked structurally on Linux — try the install, shortcuts and uninstall on a Windows machine when you can.
5. **Commit and tag** (`git tag v<version>`), push the commit and the tag.
6. **Publish a GitHub release** for the tag and attach the four files, with the GitHub CLI:

   ```bash
   gh release create v<version> app/build/dist/* --title "v<version>" --notes "<what changed>"
   ```

   or through the Releases page of the repository.
7. **Documentation** is deployed by the Pages workflow on a push that touches `docs/**`; if the UI changed, regenerate the screenshots first (`./gradlew :app:screenshots`) and update the installation page when file names or requirements change.

When a dependency changed, update `app/src/packaging/legal/third-party/` and `THIRD-PARTY.txt` before building. Changing the host JDK also needs the Temurin jmods pins updated (see [Packaging](packaging.md)).
