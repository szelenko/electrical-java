# Busbars

A busbar joins the **inputs** of neighbouring devices on one rail. It is a convenient way to feed several breakers from one supply.

![A busbar on the diagram](../../images/en/canvas-busbar.png){ loading=lazy }

## Types

| Type | Feeds (left to right) | Meaning |
|---|---|---|
| `L` | L | phase |
| `L+N` (LN) | L, N | phase and neutral |
| `3P` (L3) | L1, L2, L3 | three phases |
| `3P+N` (L3N) | L1, L2, L3, N | three phases and neutral |

The `3P` and `3P+N` types are offered by the add dialog in the "3 phases" mode. **Feeds** are terminals at the left end of the busbar that wires are attached to. The default colour of a wire started on a feed: L/L1 brown, L2 black, L3 grey, N blue.

## Adding

1. Select the device the busbar should start at (the anchor).
2. **+** → the **Busbar L**, **Busbar L+N** card (or 3P / 3P+N).

The busbar covers the anchor and all free adjacent devices to its right (at least two). If there is no free adjacent device to the right, the card is disabled with an explanation.

## Covered devices and dragging the edge

Change the length by **dragging the right edge** of the selected busbar (the handle "Drag to change the number of devices on the busbar") or with the **Number of devices** field (2 to 60 and no more than the adjacent free devices). The busbar follows the devices when they are moved.

![Busbar properties](../../images/en/props-busbar.png){ width=300 loading=lazy }

The form: **Type**, **Number of devices**, **Colour** (appearance only; a green-yellow busbar has a green body with a thin yellow dashed frame inside), **Delete busbar**. Up to 30 busbars per rail.

## Electrical meaning

- `L`: feed L joins the input of pole 1 of every covered device.
- `L+N`: feed N joins the input of pole 2 of every covered device with at least 2 poles. Poles 3–4 are never joined.
- `3P` / `3P+N`: phases are assigned **per device by its pole count**: 1 pole — the next phase; 2 poles — a phase and N; 3 poles — three phases; 4 poles — three phases and N. The phase counter runs over the devices from left to right (L1, L2, L3, L1 again…). The diagram labels the phase at every covered pole (`L1`/`L2`/`L3`/`N`, or "–"). Inserting, removing or changing the pole count of a device under the busbar **re-phases** the devices after it (wires are not changed).
- On a `3P` busbar with no N feed, the N pole of the devices under it stays unjoined — the program shows a **warning** (not an error; saving is allowed). Choose `3P+N` to join it.

## Changing the type

Changing the type deletes the wires on feeds the new type does not have (for example `3P+N → 3P` drops N; `L+N → L` drops N); the other wires stay. The program says how many wires were removed and, for three-phase busbars, that the phases of the poles may be re-assigned.

## When a busbar is invalid

A busbar is valid only if all covered items exist, are **devices** (not an ATS, an accessory or a terminal block), stand side by side (no free modules), have the same input/output position ("Input at the bottom…"), have no coil (contactor, impulse relay) and are not covered by another busbar. Otherwise the busbar is highlighted as an error, the live reasons are shown in the form and saving is refused.
