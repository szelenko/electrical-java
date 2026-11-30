# Editor overview

![The editor with numbered zones](../../images/en/editor-callouts.png){ loading=lazy }

1. **Panel header.** "Back to the panel list", the panel name, **Rename** (the name becomes an input field right in the header), **Delete** (to the trash), the indicator "All changes saved" / "● Unsaved changes" and **Export PDF**. Saving is in the **File** menu (**Save**, `Ctrl+S`; **Save as…**, `Ctrl+Shift+S`).
2. **Toolbar.** Undo, redo, delete selected; colour and cross-section of a new wire; **Rail**, **Input cable**, **Output cable**, **+** (add element), translucent mode, fullscreen mode.
3. **Canvas.** The panel diagram: a click selects, a drag moves, the mouse wheel zooms, dragging empty space pans.
4. **Properties panel.** The form of the selected item; when nothing is selected, the panel properties.
5. **Lower area.** Short circuits (or "No short circuits found"), the list of panel errors and the **Contents table** button.
6. **Zoom.** The **+**, **−** and **Fit** buttons.

While you rename the panel, the name is an input field in the header:

![Renaming in the header](../../images/en/rename-header.png){ loading=lazy }

## The toolbar

![The toolbar](../../images/en/toolbar.png){ loading=lazy }

1. Undo · 2. Redo · 3. Delete selected (`Delete`) · 4. Colour of a new wire · 5. Cross-section of a new wire, mm² · 6. Add a rail · 7. Add an input cable · 8. Add an output cable · 9. Add an element · 10. Translucent mode · 11. Fullscreen mode.

The hint over a button says what exactly will be undone ("Undo: Add wire"), and a disabled button explains why (for example "Add a rail first" or "Limit reached: 8 rails").

## Properties of the selection

Click an item on the diagram and its form appears on the right. A click on empty space clears the selection and shows the panel properties.

**Panel**: width of all rails (modules), side of the input and output cables.

![Panel properties](../../images/en/props-panel.png){ width=300 loading=lazy }

The forms of the other items are described on the pages: [rail](rails.md), [device, ATS, accessory](elements.md), [terminal block](terminal-blocks.md), [busbar](busbars.md), [cable](cables.md), [wire](wires.md). A change made in a field is applied when the field loses focus or `Enter` is pressed; `Esc` cancels editing the field.

## The lower area

- **Short circuits** — the **Show on diagram** button selects and highlights the wires of a group. See [Short-circuit check](short-circuit.md).
- **Panel errors** — the list of violations; a click on a line selects the item on the diagram.
- **Contents table** — expands a text description of the panel (cables, rails, devices, terminal blocks, busbars, wires, short circuits):

![The contents table](../../images/en/summary.png){ loading=lazy }

## Unsaved work

Changes live in memory until you choose **File → Save**. Leaving the panel or closing the window with unsaved changes asks "Leave" or "Stay". Switching the language keeps the editor and its unsaved changes.
