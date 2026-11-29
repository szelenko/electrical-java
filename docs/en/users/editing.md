# Editing: undo, copying, view

## Undo and redo

Every action is one history step: adding, deleting, dragging (a whole gesture is one step), changing a form field, switching a device. The history keeps up to **200** steps.

- **Undo**: the toolbar button or `Ctrl+Z` (`Cmd+Z`).
- **Redo**: the button, `Ctrl+Shift+Z` or `Ctrl+Y`.
- The button hint names the action ("Undo: Add wire").
- A deletion that removes wires (for example of a device) is undone together with those wires.
- Undoing back to the saved state makes the panel "clean" again — "All changes saved".
- While a wire is being drawn, `Ctrl+Z` and the Undo button remove the last bend and then cancel the wire itself.

The shortcuts do not work while the focus is in a text field or a list of a form.

## Copying by dragging

Drag a device, ATS, accessory or terminal block and release the mouse button with `Ctrl` (`Cmd` on macOS) held: a **copy** is created with all settings and new identifiers, **without wires**; the original stays. The key is checked at the moment of release. An invalid place (taken, off the rail) creates nothing and the program explains why ("… The copy was not created"). Busbars are not copied.

## Translucent mode

The eye button on the toolbar. The bodies of devices, ATS, blocks and busbars become see-through, so the wires beneath are visible and selectable. Moving and copying items and dragging a busbar edge are disabled; selecting, switching a device, drawing and editing wires keep working. The mode is remembered between runs (it is a view setting, not part of the panel).

![Translucent mode](../../images/en/canvas-translucent.png){ loading=lazy }

## Zoom, pan, fullscreen

- The **mouse wheel** zooms around the pointer; the **+** and **−** buttons around the centre; **Fit** fits the whole drawing (with its bends) in the window. The first view of a panel is fitted automatically.
- **Dragging empty space** pans the diagram.
- **Fullscreen mode** is a toolbar button; leaving the editor turns it off.

## Deleting

`Delete` or `Backspace` (or the "Delete selected" button) deletes the selected item together with its attached wires; the program says how many wires were removed. It is one undo step. Deleting a device under a busbar reduces its device count; a busbar left with fewer than two devices is deleted together with the wires on its feeds.
