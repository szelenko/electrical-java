# Wires

A wire joins two points: a pole terminal of a device (input or output), an input or output of an ATS, a coil terminal, an accessory terminal, a contact of a terminal block, a wire of a cable (input or output) or a busbar feed.

## Drawing

1. Click the starting terminal — a wire starts (a rubber-band line follows the pointer).
2. Click free space of the canvas to add **bends**; lines are always orthogonal (horizontal and vertical), each bend snaps to the axis of the previous point.
3. Click the end terminal — the wire is done and selected.

`Backspace` removes the last bend (with no bends it does nothing). `Ctrl+Z` also removes the last bend and, with no bends, cancels the wire. `Esc` cancels the wire. Clicking the terminal the wire started from also cancels it. The two ends of a wire must be different terminals.

![Drawing a wire](../../images/en/wire-drawing.png){ loading=lazy }

Limits: up to 5000 wires per panel, up to 50 bends per wire. The program explains above the diagram when a limit is reached or the bends push the drawing past the allowed size.

## Colour and cross-section

On the toolbar you set the **Wire colour** and **Wire cross-section, mm²** for new wires (1, 1.5, 2.5, 4, 6 — the cross-section only affects the line thickness). The colours are brown, black, red, blue, grey, green-yellow. These colours are informational and do not depend on the theme.

The **default colour of a new wire** comes from the starting terminal:

1. a cable wire — the colour of that wire;
2. a contact of a coloured terminal block — the colour of the block;
3. a busbar feed — by role: L/L1 brown, L2 black, L3 grey, N blue;
4. otherwise — the colour of a wire already attached to that terminal;
5. otherwise — the colour chosen on the toolbar.

The colour and cross-section of an existing wire are changed in its form.

## Selecting a wire and its form

Click a wire — its form appears ("Wire #N", from where to where, **Colour**, **Cross-section**) and white bend markers. Buttons: **Re-route** and **Delete wire**.

![A selected wire](../../images/en/wire-selected.png){ loading=lazy }
![Wire properties](../../images/en/props-wire.png){ width=300 loading=lazy }

## Editing bends

- **Drag** a white marker to move a bend.
- **Double-click the line** to add a bend on that segment, **double-click a marker** to delete it.
- **Re-route** drops your bends and builds the automatic route.

Every change of bends is one undo step. When you move a device or change the rail width or cable sides, the program adjusts the routes automatically (shifts them, rebuilds automatic ones or fixes the end segments of your own).

## How wires are drawn

Wires are drawn **under** the bodies of devices, blocks, busbars and cable boxes; terminals, cable wire points, busbar feeds and toggle zones are drawn **above** the wires. A green-yellow wire is drawn green with a yellow dash. In the dark theme every wire gets a thin light casing so that it stays visible.
