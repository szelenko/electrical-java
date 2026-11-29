# Cables

Cables are the entry and exit points of the panel. **Each wire of a cable** is a separate connection point that panel wires attach to.

![Cables at the top of the diagram](../../images/en/canvas-cables.png){ loading=lazy }

## Input cable

A panel always has at least one input cable (the last one cannot be deleted); the maximum is 20. A new panel is created with one. The **Input cable** button adds another.

![Input cable properties](../../images/en/props-cable-input.png){ width=300 loading=lazy }

The form: **Mark** (up to 16 characters, drawn next to the cable, not the same as the rating), **Voltage, V** (default 230), **Frequency, Hz** (50), **Cross-section, mm²** (4), the list of **Cable wires**. Voltage accepts one decimal place, frequency and cross-section two. The rating is shown in the cable tooltip ("Input cable: 230 V / 50 Hz / 4 mm²").

Each wire of an input cable is a separate **source potential** in the [short-circuit check](short-circuit.md).

## Output cable

A cable that comes into the panel from lighting or sockets; up to 100 cables. The **Output cable** button.

![Output cable properties](../../images/en/props-cable-output.png){ width=300 loading=lazy }

The form: **Mark**, **Description** (up to 255 characters), **Load** — **Socket** (default) or **Lighting** (only changes the icon on the diagram), the cable wires.

## Cable wires

A cable has 1 to 4 wires; each has a colour (brown, black, red, blue, grey, green-yellow). A new cable gets two wires: brown and blue. **Add cable wire** adds a blue wire; next to each wire are a colour choice and a delete button (the last wire cannot be deleted). Deleting a cable wire or the cable itself also deletes the panel wires attached to it (the program says how many; one undo step).

## Cable sides

In the panel properties you set the **Input cable side** and the **Output cable side**: top, bottom, left, right (default inputs on top, outputs at the bottom). Any combination is allowed, including both kinds on the same side — then the inputs come first (in order), followed by the outputs.

- Changing a side is one undo step; wires attached to the cables whose side changed get a **fresh automatic route** (your own bends are dropped), and the other wires are adjusted.
- A side with no cables takes no space.
- Cables on one side **wrap onto new lines**: on the top and bottom, inputs wrap when they do not fit in half of the sheet width and outputs when they do not fit in the rail width; on the left and right, outputs wrap when they do not fit in the height of the rails and inputs never wrap. Adding, removing or resizing output cables, or changing the rail width, can move output cables between lines — wires are adjusted. The automatic route from an outer line passes through the gaps between cables of the inner lines and never crosses a cable.

The diagram caption is "In N" / "Out N" (the number within its own kind) plus the cable mark; the full text is in the tooltip.
