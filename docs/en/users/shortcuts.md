# Keyboard shortcuts

On macOS use `Cmd` instead of `Ctrl`. The editor shortcuts do not work while the focus is in a text field, a list or a checkbox of a form (there the keys do their own job).

## Menu shortcuts

These work on every screen (also while a text field has the focus):

| Keys | Action |
|---|---|
| `Ctrl+N` | File → New panel |
| `Ctrl+O` | File → Import panel |
| `Ctrl+S` | File → Save (editor) |
| `Ctrl+Shift+S` | File → Save as (editor) |
| `Ctrl+Q` | File → Exit |
| `F1` | Help → Documentation |

A text field does not use these keys, so they work there too; a value typed in a field is committed before saving. On macOS the menu is shown in the system menu bar; this has **not been verified** on a Mac, and there `Cmd+Q` is left to the system (no accelerator is set on **Exit**), so use **File → Exit** for the unsaved-changes question.

## Keyboard

| Keys | Action |
|---|---|
| `Ctrl+Z` | Undo (while drawing a wire — remove the last bend, then cancel the wire) |
| `Ctrl+Shift+Z`, `Ctrl+Y` | Redo |
| `Delete`, `Backspace` | Delete the selection |
| `Backspace` while drawing a wire | Remove the last bend |
| `Esc` | Cancel drawing a wire |
| `Enter` in a form field | Apply the value |
| `Esc` in a form field | Revert to the previous value |
| `Ctrl` when releasing a dragged element | Create a copy instead of moving |


## Mouse

| Gesture | Action |
|---|---|
| Click | Select an item; on empty space — clear the selection |
| Click on the lever of a device or ATS | Switch the state |
| Drag an item | Move it (to another rail or into a terminal row, depending on its kind) |
| Drag the right edge of a busbar | Change the busbar's device count |
| Click a terminal | Start or finish a wire |
| Click on the canvas while drawing | Add a bend |
| Drag a bend marker | Move the bend |
| Double-click a wire line / a marker | Add a bend / delete the bend |
| Mouse wheel | Zoom around the pointer |
| Drag empty space | Pan |
