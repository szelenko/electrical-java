# DIN rails

A panel has up to **8** DIN rails. Add a rail with the **Rail** button on the toolbar — it appears at the bottom of the rail area.

![Rail properties](../../images/en/props-rail.png){ width=300 loading=lazy }

## Properties

- **Distance from the previous rail, mm** — measured between rail axes; for the first rail from the top of the rail area. A new rail defaults to 150 mm.
- **Delete rail** — together with everything on it (devices, terminal blocks, busbars) and the wires attached to them. It is one undo step, and the program says how many wires were removed.

## Rail width

The width is **one value for the whole panel**, set in the panel properties (click empty canvas space): **Width of all rails, modules** — 1 to 60, default 60. One module is 17.5 mm. The same width applies to both terminal rows. The width cannot be reduced below what the items on the rails and the terminal rows need: "Rails cannot be narrower than the items mounted on them".

## What stands on a rail

Everything on a rail (devices and terminal blocks) takes a whole number of modules, must not overlap another item and must fit in the rail width. A new element is put in the first free place of the **selected** rail (or the rail of the selected element, busbar or block; without a selection, the first rail). When there is no room the button is disabled with the reason "There is no free space on the rail".

![Two rails with devices](../../images/en/canvas-busbar.png){ loading=lazy }
