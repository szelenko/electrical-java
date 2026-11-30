# Updates

Electrical can check whether a newer version has been published and install it. This is the **only** place where the application uses the network.

## What is sent

One HTTPS request to the public GitHub Releases of the project (`https://api.github.com/repos/szelenko/electrical-java/releases/latest`) with the headers `Accept` and `User-Agent: Electrical/<version>`. Nothing else is sent: no panels, no identifiers, no personal data. If you choose to update, the new version is downloaded from the same release (one installation file and `SHA256SUMS.txt`). Without a network the application works exactly as before.

## When it checks

- **Automatically at startup**, silently, at most **once per 24 hours** after the last **successful** check. If you are offline or the check fails, nothing is shown and the next start tries again.
- **By hand**: the **Updates → Check for updates** menu in the top bar (next to **Help**). Here the result is always shown: "You have the latest version", a new version, or a message that the check failed (for example that GitHub's request limit has been reached and you should try later). The menu item is disabled while a check or an update is in progress. The proxy of the system is used when there is one.

To switch the automatic check off, clear **Updates → Check for updates automatically**. The choice and the time of the last check are kept in `settings.properties` (`updates.autoCheck`, `updates.lastCheck`, `app.lastRunVersion`) in the [data folder](installation.md#where-the-data-is).

## A new version

The dialog shows your version, the new one and the release notes, with the buttons **Update** and **Later**. Drafts and pre-releases are ignored.

How the update goes depends on how Electrical is installed:

| Installation | What **Update** does |
|---|---|
| **Windows** (setup `.exe`) | Downloads `Electrical-Setup-<version>.exe`, verifies it, makes a backup, **starts the setup and then closes the application** right away; the setup waits up to about 15 seconds for the application to end and updates the installation in place (the last page offers to start Electrical). If it still says Electrical is running, close it and press **Retry**. The downloaded setup file stays in the temporary folder (`electrical-update-…`) because it is in use when the application exits; the system cleans it up later. |
| **Linux AppImage** | Downloads `Electrical-<version>-x86_64.AppImage`, verifies it, makes a backup and replaces the AppImage file you started the application from. Then **Restart now** starts the new one (it waits until the old process has ended). The file **keeps its old name** (for example `Electrical-1.2.0-x86_64.AppImage` now holds a newer version); rename it if you wish. |
| **Linux `.deb`** (`/opt/electrical`) | Downloads `electrical_<version>_amd64.deb`, verifies it and makes a backup when you press **Open the installer and close the application** (the package opens in the system installer and the application closes). Installing a package needs administrator rights; the dialog also shows the command to run in a terminal (with a copy button): `sudo apt install <path to the file>`. The application closes only when the system installer was really started; otherwise it stays open and the command is shown again. **Later** deletes the downloaded file, so run the command before you close the dialog. |
| **macOS, a development run, anything else** | Only tells you about the new version; the button opens the release page in the browser. |

The download has a progress window and can be cancelled. Every file is checked against `SHA256SUMS.txt` of the same release; if the checksum does not match, the file is deleted and the update is cancelled. While the backup is made a small "Preparing the update" window blocks the application, so nothing can be edited meanwhile. Right before the application exits you are asked about unsaved changes, including a panel you left earlier without saving.

## Your panels survive an update

The panels and settings live in the [data folder](installation.md#where-the-data-is), outside the installation folder. The Windows setup, the AppImage replacement and the `.deb` package only replace the program files and never touch the data folder.

In addition, **before installing** the application writes a zip copy of the data folder (panels and settings, not the `backups` folder itself) to `<data folder>/backups/electrical-backup-<date>-<time>.zip` (the time is UTC) and keeps the **5 newest** copies. If the backup cannot be made, nothing is installed. To go back, unpack the zip into the data folder while the application is closed.

### After an upgrade by any means

The application remembers the version that ran last (`app.lastRunVersion` in `settings.properties`). When it starts as a different version — after an update, but also after `apt install`, a setup run by hand or a replaced AppImage — it makes the same zip backup **before the storage is opened** and then records the new version. At the very first start with nothing recorded, a backup is made only if the data folder already holds panels.

## Integrity and trust

The checksum protects against a damaged or incomplete download, **not** against a malicious release: `SHA256SUMS.txt` comes from the same release and is not signed. What you trust is the GitHub account that owns the repository. Files are downloaded only from `https://github.com/szelenko/electrical-java/releases/download/`, at most 512 MiB each, and a file whose size differs from the announced one is refused.

## If an update was interrupted

If the application or the computer stopped in the middle of an update (a failed setup, a power loss), your panels are safe (see the backup above). Download the setup, AppImage or package of the latest version again from the [release page](https://github.com/szelenko/electrical-java/releases/latest) and run it — for Windows, run `Electrical-Setup-<version>.exe` again.
