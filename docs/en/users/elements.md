# Elements: devices, ATS, accessories

All elements are added with the **+** (Add element) dialog and go onto the selected rail. The dialog has a **1 phase / 3 phases** switch (remembered between runs): it only sets the defaults of the new element.

![Add dialog, 1 phase](../../images/en/add-element.png){ width=380 loading=lazy }
![Add dialog, 3 phases](../../images/en/add-element-3p.png){ width=380 loading=lazy }

The dialog is **resizable**: drag its edges or corners (or maximise it) and the cards reflow to the new width; there is a minimum size that keeps the mode switch and a card visible. The size is remembered between runs (and kept inside the screen the dialog opens on). The dialog scrolls: the cards are grouped into **Protection**, **Switching**, **Loads** and **Terminals and busbars**, and the screenshots show only the top groups — scroll for the rest. A card that cannot be added right now is disabled and shows the reason.

## Devices

Every device has a **style** (look and creation defaults). A new device is always **on**.

| Style | 1 phase: modules / poles | 3 phases: modules / poles |
|---|---|---|
| Breaker | 1 / 1 | 3 / 3 |
| RCD | 2 / 2 | 4 / 4 |
| RCBO | 2 / 2 | 4 / 4 |
| Voltage relay | 2 / 2 (pole 2 — N — is transit) | 4 / 4 (pole 4 is transit) |
| Switch-disconnector | 2 / 2 | 4 / 4 |
| Contactor (has a coil) | 1 / 2 | 2 / 4 |
| Impulse relay (has a coil) | 1 / 1 | 1 / 1 |

The defaults apply only at creation; changing the style later keeps the width and the pole count.

![Device properties](../../images/en/props-device.png){ width=300 loading=lazy }

The device form: **Name** (up to 16 characters), **Marking** (up to 6), **Style**, **Width, modules**, **Number of poles**, the **On** checkbox, **Input at the bottom, output at the top** and **Transit poles**.

- **Poles.** Each pole has an input and an output terminal. Limit: at most **4 poles per module** of width. Reducing the pole count deletes the wires on the vanished terminals (one undo step, the number of removed wires is shown).
- **On / off.** Switches the device in the short-circuit check. On the diagram you can switch it by clicking the lever (the toggle zone) — one undo step.
- **Transit pole** conducts regardless of the device state (for example only the phase is switched while the neutral passes through). A small mark by its terminals shows it.
- **Input at the bottom, output at the top** swaps inputs and outputs; wires stay on the same logical terminals.
- **Coil** (contactor, impulse relay): extra terminals A1 on the input edge and A2 on the output edge. They **join nothing** — they only take wires. Density rule: `poles + 1 ≤ 4 × width`. A device with a coil cannot be covered by a busbar. Changing to a style without a coil deletes the wires on A1/A2.

## ATS (automatic transfer switch)

A separate kind of element with the states **A**, **B** and **0** (off), a minimum width of **2 modules** (default 2 for 1 phase, 4 for 3 phases), no pole count field, no transit.

![ATS properties](../../images/en/props-ats.png){ width=300 loading=lazy }

- **Phases** 1 or 3. Inputs: source A (L, N / L1 L2 L3 N) and source B; outputs: L, N (or L1 L2 L3 N). Output `i` joins the input of source A in state A and the input of source B in state B; in state 0 nothing is joined. The ATS itself never joins sources A and B.
- Changing 3 → 1 phase deletes the wires on the L2, L3 terminals (inputs 4–7, outputs 2–3); 1 → 3 deletes nothing. The width stays.
- The kind (device or ATS) cannot be changed after creation.

![An ATS on the diagram](../../images/en/canvas-ats.png){ loading=lazy }

## Accessories

No poles and no state: a load or a protection. Their terminals **join nothing**; an accessory is never covered by a busbar. The type is fixed at creation.

| Type | Phases | Default width | Terminals (input edge → output edge) |
|---|---|---|---|
| Surge protector | 1 | 2 | L, N → PE |
| Surge protector | 3 | 4 | L1 L2 L3 N → PE |
| Socket | — | 3 | L, N, PE → — |
| Indicator lamp | 1 | 1 | L, N → — |
| Indicator lamp | 3 | 1 | L1 L2 L3 N → — |

![Accessory properties](../../images/en/props-accessory.png){ width=300 loading=lazy }
![Accessories on the diagram](../../images/en/canvas-accessories.png){ loading=lazy }

The accessory form: **Name**, **Marking**, type, **Phases** (for the surge protector and the lamp), **Width**, **Inputs at the bottom, outputs at the top**. Changing phases 3 → 1 keeps the wires on the shared terminals (L/L1, N, PE) and deletes the wires on L2/L3.

## Names and markings

**Name** (up to 16 characters) and **Marking** (up to 6) are free text drawn on the body and included in the contents table and the PDF. Length is counted in Unicode characters; a counter `n/16` is shown by the field.

## Moving, copying, deleting

Drag an element to another place of the rail or to another rail. If you release with `Ctrl` (`Cmd` on macOS) held, a **copy** is created with all settings but without wires. If the place is taken nothing happens and the program explains why. Deleting (`Delete` or the button in the form) also removes the attached wires. More: [Editing](editing.md).
