# FAQ and troubleshooting

??? question "Where are my panels? How do I move them?"
    In the [data folder](installation.md#where-the-data-is): one `<id>.json` file per panel. Copy the files to another computer or use export/import in the panel list.

??? question "\"The application is already running: the panel storage is used by another instance\""
    Only one instance of the application can use the data folder at a time (protection against concurrent writes). Close the other Electrical window — also one in the background or in another user session. If the application crashed, the lock disappears with the process; you do not need to delete the `.lock` file.

??? question "The list shows \"Files that could not be read\""
    These are files in the data folder that are not panels of this version. The program **does not change** them. Reasons: "The file is damaged or has an invalid format", "Unsupported file format version", "The panel id does not match the file name", "The file is too large" (over 64 MB), "The file could not be read" (permissions). Fix or remove the file by hand.

??? question "\"The file was created by a newer version of the application\""
    The file was written by a newer Electrical than yours. Update the application. The program never loads such a file on a best-effort basis, to avoid damaging data.

??? question "The panel will not save"
    The message is "The panel cannot be saved: it has errors. They are highlighted on the diagram and listed below." Saving is refused while there are violations. Look at the "Panel errors" list under the diagram; a click on a line selects the problem item. See [Saving](saving.md).

??? question "A panel cannot be restored from the trash"
    An active panel already has that name. Rename the panel in the trash and restore it again.

??? question "The editor will not let me change anything"
    The panel was opened from the trash — it is read-only. Restore it.

??? question "Windows shows \"Windows protected your PC\""
    The installer is not signed. Choose **More info → Run anyway**. You can verify the file with `SHA256SUMS.txt`.

??? question "The AppImage does not start: FUSE"
    FUSE 2 is required. Install its package or run `./Electrical-<version>-x86_64.AppImage --appimage-extract-and-run`. An X11/XWayland session is also required.

??? question "A \"?\" appears in the PDF instead of a character"
    None of the embedded fonts has that character (emoji, right-to-left scripts, etc.). Replace it in the name or description. See [PDF export](pdf-export.md#fonts-and-symbols).

??? question "The drawing in the PDF is very small"
    Choose A3 and/or the orientation that fits the diagram's proportions better; the dialog shows the scale. You can also reduce the number of rails or the rail width.

??? question "\"Could not determine the data directory\""
    The user's home folder is unknown. Set the folder explicitly: `-Delectrical.data.dir=/path` (via `JAVA_TOOL_OPTIONS`).

??? question "Will an update delete my panels?"
    No. The panels live in the [data folder](installation.md#where-the-data-is), outside the installation; installers never touch it, and a zip copy is made in its `backups` folder before every update. See [Updates](updates.md).

??? question "Can I open a panel from the web edition?"
    Yes. Export the panel in the web edition and use **Import panel** in the panel list here; the web edition imports files exported from here the same way (it gives the panel a new id, and its export needs a saved panel in the current layout). See [Export and import](panels.md#export-and-import).
