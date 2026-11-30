# Installation

Ready-made builds are on the [Releases](https://github.com/szelenko/electrical-java/releases) page of the repository. `SHA256SUMS.txt` next to the files lets you verify a download.

| System | File |
|---|---|
| Windows (64-bit) | `Electrical-Setup-<version>.exe` |
| Linux, any distribution | `Electrical-<version>-x86_64.AppImage` |
| Debian / Ubuntu | `electrical_<version>_amd64.deb` |

macOS: an installer is configured in the build, but there are no ready-made macOS files yet.

## Windows

1. Run `Electrical-Setup-<version>.exe`. Administrator rights are **not needed**: the application is installed for the current user into `%LOCALAPPDATA%\Programs\Electrical`.
2. The installer (Ukrainian or English, following the Windows language) shows the Electrical licence first, then the notices of third-party libraries. You may then add a desktop shortcut. A Start menu entry is always created.
3. Running a newer installer again updates the installed version in the same folder.

!!! warning "SmartScreen warning"
    The installer is **not signed** with a code-signing certificate, so Windows SmartScreen shows "Windows protected your PC". Choose **More info**, then **Run anyway**.

32-bit Windows is not supported: the installer says so. If the application is running during an install or uninstall, the installer asks you to close it (Retry / Cancel).

Uninstall: Settings, Apps. **Your panels are not removed** — they live in `%APPDATA%\Electrical`.

## Linux: AppImage

```bash
chmod +x Electrical-<version>-x86_64.AppImage
./Electrical-<version>-x86_64.AppImage
```

The AppImage is portable: it contains its own runtime, so no Java is needed on the system. Requirements: x86-64, glibc 2.17 or newer, an X11 or XWayland session and the GTK 3 libraries (present on any desktop distribution).

Running it needs **FUSE 2**. If it is missing (typical on recent Ubuntu), install the FUSE 2 package or run without FUSE:

```bash
./Electrical-<version>-x86_64.AppImage --appimage-extract-and-run
```

Uninstall: delete the file. Panels stay in `~/.local/share/electrical`.

## Linux: deb

```bash
sudo apt install ./electrical_<version>_amd64.deb
```

The application appears in the application menu (group "Office", package `electrical`). Uninstall: `sudo apt remove electrical`; the data folder in your home directory is left alone.

## Documentation

Every installation carries an offline copy of this documentation (the **Help** button in the top bar or `F1`), opened in your browser from the installation folder; it needs no network (on Linux it is copied to `~/Electrical/docs/<version>/` first, so that any browser can read it; the folder can be deleted). See [Appearance, language, settings](settings.md#help-documentation).

## Where the data is

One `<panel id>.json` file per panel in the data folder:

| System | Folder |
|---|---|
| Windows | `%APPDATA%\Electrical` |
| Linux | `$XDG_DATA_HOME/electrical` or `~/.local/share/electrical` |
| macOS | `~/Library/Application Support/Electrical` |

The same folder holds `settings.properties` (theme, language, phase mode, translucent mode, update-check settings), the `backups` folder (zip copies made before an [update](updates.md)) and a technical `.lock` file. Uninstalling the application does **not** touch the folder — delete it by hand to remove the data for good. Another folder can be set with the system property `electrical.data.dir` (for example `JAVA_TOOL_OPTIONS=-Delectrical.data.dir=/path`).

Installers and updates never touch the data folder; see [Updates](updates.md).

To move panels to another computer, copy the `.json` files into its data folder or use [export and import](panels.md#export-and-import).
