# Short-circuit check

The program checks the diagram after every change and shows the result below it: "No short circuits found" or "Short circuits: N".

## What counts as a short circuit

Each wire of each **input cable** is a separate **source potential**. A short circuit is any electrically joined group that contains **two or more different sources** (for example the phase and neutral of one supply, or two different phases).

What joins potential:

- panel wires;
- device poles **that conduct**: the device is on or the pole is transit (joins that pole's input and output);
- the ATS by its state: in state A the output is joined to the input of source A, in state B to source B, in state 0 to nothing; the ATS never joins sources A and B themselves;
- terminal blocks (all contacts of a block are joined);
- busbars (see [Busbars](busbars.md)).

**Join nothing**: coil terminals (contactor, impulse relay) and accessory terminals (surge protector, socket, lamp) — they are an impedance, not a conductor. Wire colours are informational and are not used in the check.

## How it is shown

![A short circuit on the diagram](../../images/en/short-circuit.png){ loading=lazy }

- The wires of the group are highlighted with a **magenta halo** (a colour that is none of the wire colours) on the diagram.
- Below the diagram: "Short circuits: N" and a line per group: **Sources** (which wires of input cables met) and the group's **wires**. The **Show on diagram** button selects and highlights the wires of the group.
- The casing of a wire is a separate indication based on the same connections: it only shows that the wire is energised and does not change with a short circuit. The halo (wider than the casing) stays visible around it. See [Wires](wires.md).
- The count is also in the "Contents table" and in the PDF stamp.

![The list of short circuits](../../images/en/short-circuit-list.png){ loading=lazy }

![The halo around the wires of a group](../../images/en/short-circuit-canvas.png){ loading=lazy }

## What the check does NOT do

Only **short circuits** are checked — the caption "Only short circuits are checked" says so. The program does **not** detect other unsafe wiring that is not a short circuit: for example a 230 V lamp or coil across two phases, L and N swapped on a socket, an unconnected PE, a coil fed from two different sources. That would need typed potentials (L/N/PE), which the model does not have: sources are untyped and colours are informational. The check does not replace a calculation or a review of the diagram by a specialist.

## Short circuits and saving

Saving a panel with a short circuit is **allowed**: afterwards the program says "Saved. Warning: short circuits found: N". The PDF is exported too, with the short circuits marked by the halo. More: [Saving](saving.md).
