# Panel list and trash

## The panel list

The **My panels** screen lists panels, most recently changed first; a page holds up to 30 (page switcher at the bottom). A row shows the name (click it to open the panel in the editor), the date of the last change and the action buttons.

![The panel list](../../images/en/panel-list.png){ loading=lazy }

| Action | What happens |
|---|---|
| **Create panel** | Asks for a name and creates a panel with one input cable; opens it in the editor. |
| **Rename** | Changes the name. |
| **Duplicate** | Creates a copy with a new id; suggests the name "<name> (copy)". |
| **Export panel** | Writes the panel to a chosen `.json` file. |
| **Import panel** | Reads one or more `.json` files and `.zip` bundles as new panels. |
| **Export all** | Writes all active panels (not the trash) to one `.zip` bundle, `electrical-panels-<date>.zip` by default. Disabled while there are no panels. |
| **Delete** | After confirmation moves the panel to the trash. |

**Panel name**: trimmed, at most 100 characters, no control characters, unique among panels outside the trash (case-insensitive). A duplicate name is refused and the dialog stays open.

![The create dialog](../../images/en/create-dialog.png){ width=420 loading=lazy }

### Files that could not be read

A file in the data folder that is not a panel of this version (damaged, foreign format, created by a **newer** version of the application, too large) is listed at the bottom with the reason and is **never changed**. Such a file does not hide the other panels.

### Export and import

- Export writes a file in the panel file format, exactly what the storage holds. The format is shared with the web edition: a panel exported from the web edition opens here with **Import panel**, and a file exported here opens in the web edition (it gives the panel a new id; its export needs a saved panel in the current layout). If the panel is in the trash, the trash mark is cleared in the file — it will be an ordinary panel.
- Import: if the id is already in use the panel gets a new id; if the name is taken a suffix is added ("(imported)", "(imported) 2", …); an unusable name is refused; content with violations is imported and opens with the errors highlighted (saving is refused until they are fixed). An unreadable file (not JSON, unknown or newer format version) is refused and nothing is stored.
- Bundle: a `.zip` whose entries are ordinary panel files at the archive root, named `<panel name>.json` (names that differ only in letter case get " (2)", " (3)", … before `.json`). The same bundle is produced and read by the web edition.
- Import accepts several files at once, and zip bundles (every `.json` entry at any depth; `__MACOSX/` and hidden files are skipped). Each panel is imported on its own by the rules above: one failure does not stop the others, and panels imported earlier in the same batch count for the name suffix. A single `.json` file is imported silently; for several files or any bundle a summary shows "Imported N, failed M" with the new name or the reason for each file. Limits per bundle: the file at most 50 MiB, at most 500 `.json` entries, each entry at most 6 MiB and at most 200 MiB of data in total; a bundle over a limit is refused as a whole (others in the batch are still imported).
- The suggested file name comes from the panel name: the characters `/ \ : * ? " < > | %` and control characters become `_`.

## The trash

The **Trash** button in the top bar opens the trash: deleted panels, most recently deleted first, with the deletion date.

![The trash](../../images/en/trash.png){ loading=lazy }

- **Restore** returns the panel to the list. If an active panel already has that name, restoring is refused: **rename** the panel in the trash first and restore it again.
- **Delete permanently** erases the file after confirmation. This cannot be undone.

A panel in the trash opens read-only ("The panel is in the trash. Editing is disabled."): you can look at the diagram, rename the panel and export a PDF.
