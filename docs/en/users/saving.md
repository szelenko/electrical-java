# Saving

The panel is written to a `<id>.json` file in the [data folder](installation.md#where-the-data-is). The write is atomic: a temporary file first, then a replace — a power failure or crash never leaves a half-written panel.

## Rules

| Panel state | What happens on save |
|---|---|
| All fine | The panel is written: "Saved." |
| It has **violations** (errors) | The save is **refused**: "The panel cannot be saved: it has errors. They are highlighted on the diagram and listed below." The first item with an error is selected. |
| It has **short circuits** | The panel is written, but the program **warns**: "Saved. Warning: short circuits found: N". |

Violations are breaches of the domain rules that may not be saved: for example items on a rail overlap or do not fit, a busbar is invalid, a name is empty or too long. The editor prevents most of them altogether; they are possible mainly in a **file that was opened or imported from outside**. Such a panel opens with the errors highlighted and a "Panel errors" list — a click on a line selects the item.

![A panel with errors](../../images/en/violations.png){ loading=lazy }

## Save and Save as

**File → Save** (`Ctrl+S`) is enabled only when there are unsaved changes. Next to it is the indicator "● Unsaved changes" / "All changes saved". Undoing all changes back to the saved state makes the panel "clean" again.

![The header with unsaved changes](../../images/en/header-unsaved.png){ loading=lazy }

**File → Save as…** (`Ctrl+Shift+S`) asks for a new name and creates a **copy** of the panel with its current content, unsaved changes included, then opens the copy. The original keeps its last saved state. The same checks as for Save apply: a panel with errors is refused (the errors are shown), short circuits only warn. Save as is disabled for a panel in the trash.

Backup (**File → Backup → Export all panels…**) writes the **saved** versions of the panels; unsaved changes of the open panel are not included.

## Leaving without saving

Going to the list, the trash, importing a panel, creating a new one, **Exit** or closing the window with unsaved changes asks "Leave" / "Stay". Switching the language does not lose changes.

## A panel in the trash

It opens read-only: nothing can be changed and Save and Save as are disabled.

## The panel name

Renaming (in the list, in the trash or in the editor header) is saved immediately, separately from the content. The name is unique among panels outside the trash (case-insensitive).
