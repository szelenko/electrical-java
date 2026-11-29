# File format

A panel is one UTF-8 JSON file named `<panel id>.json`. The authoritative description is the Javadoc of `PanelCodec` (`core/.../format`); this page is a summary.

```json
{
  "formatVersion": 1,
  "id": "1dc00bce-3222-460f-b511-7ebcea686e32",
  "name": "Apartment: main panel",
  "createdAt": "2026-11-26T20:15:00Z",
  "updatedAt": "2026-11-29T18:42:00Z",
  "content": {
    "railWidthModules": 20,
    "inputCableSide": "top",
    "outputCableSide": "bottom",
    "inputCables": [
      { "id": "…", "label": "Mains", "voltageTenths": 2300, "frequencyHundredths": 5000,
        "crossSectionHundredths": 400, "wires": [ { "id": "…", "colour": "brown" } ] }
    ],
    "outputCables": [
      { "id": "…", "label": "XS1", "description": "Kitchen sockets", "load": "socket", "wires": [ … ] }
    ],
    "terminalRow": [],
    "bottomTerminalRow": [
      { "id": "…", "offsetModules": 4, "widthModules": 3, "terminalCount": 6, "colour": "blue", "label": "N" }
    ],
    "rails": [
      { "id": "…", "spacingTenths": 1300,
        "elements": [
          { "kind": "device", "id": "…", "offsetModules": 0, "widthModules": 1, "label": "C16",
            "marking": "QF1", "sidesSwapped": false, "style": "breaker", "on": true,
            "poles": [ { "transit": false } ] }
        ],
        "terminalBlocks": [ { "id": "…", "offsetModules": 14, "widthModules": 1, "terminalCount": 4,
                              "colour": "green-yellow", "label": "PE" } ],
        "busbars": [ { "id": "…", "type": "LN", "colour": null, "firstElementId": "…", "count": 4 } ] }
    ],
    "wires": [
      { "id": "…", "colour": "brown", "crossSection": "4",
        "start": { "kind": "cableWire", "cableWireId": "…" },
        "end": { "kind": "pole", "elementId": "…", "poleIndex": 0, "side": "input" },
        "bends": [ { "x": 100, "y": 1100 }, { "x": 244, "y": 1100 } ] }
    ]
  }
}
```

## Fields

- **Top level:** `formatVersion` (integer), `id` (UUID, equal to the file name), `name`, `createdAt`, `updatedAt` and — only for a panel in the trash — `trashedAt` (UTC ISO-8601, whole seconds), `content`.
- **Content:** `railWidthModules`, `inputCableSide`, `outputCableSide` (`top`/`bottom`/`left`/`right`), `inputCables`, `outputCables`, `terminalRow`, `bottomTerminalRow`, `rails`, `wires`. There is no `layoutVersion`: only the current drawing layout exists.
- **Rails** hold `elements` (`kind` is `device`, `ats` or `accessory`), `terminalBlocks` and `busbars`. A device has `style`, `on` and `poles` (`transit` per pole); an ATS `state` (`A`/`B`/`off`) and `phases`; an accessory `accessoryType` and `phases` (`null` for a socket).
- **Wire endpoints** have a `kind`: `pole` (`elementId`, `poleIndex`, `side` = `input`/`output`/`coil`), `terminal` (`terminalBlockId`, `terminalIndex`, `contactSide`), `cableWire` (`cableWireId`), `busbar` (`busbarId`, `feedIndex`).
- **Colours:** `black`, `brown`, `red`, `blue`, `grey`, `green-yellow`; terminal blocks and busbars also allow `null` (default grey).

## Units: no floating-point noise

The file holds **no floating-point numbers**. Lengths (bend coordinates, rail spacing) are integer **tenths of a millimetre**; the cable voltage is integer **tenths of a volt** (`2300` = 230.0 V); frequency and cross-section are integer **hundredths** (`5000` = 50 Hz, `400` = 4 mm²). The wire cross-section is a code from the series `1`, `1.5`, `2.5`, `4`, `6`. Conversion to and from decimals happens only at the codec/UI edge. Decimals, exponents, non-finite and out-of-range numbers are rejected on reading.

## Ids

Ids are lowercase RFC 4122 UUID strings, unique within the panel (including cable wires, blocks and busbars). Terminal blocks are addressed by id across the whole panel. The panel `id` is stable: the storage is keyed by it, the name is a unique attribute and never a file name.

## Strictness

Reading checks the **structure**: types, required fields, **no unknown properties**, known enum values, duplicate keys and trailing tokens rejected, no unpaired surrogates in strings. Domain rules are checked separately by `PanelValidator`. A file that fails validation can still be opened (it shows its violations) but cannot be saved.

## Versioning rule

`formatVersion` is currently **1**.

- **Every change of the format** (a field added, removed, renamed, re-scaled, or a changed meaning) **bumps `formatVersion`** — the reader rejects unknown properties, so a new file must never be misread by an old build, nor an old one by a new build.
- A missing, invalid or older version → "unsupported version"; a **greater** version → a distinct "created by a newer version" error. Nothing is ever loaded on a best-effort basis.
- Older versions will go through a single migration hook when version 2 exists.

## Metadata, trash and exchange

The trash state lives in the panel file (`trashedAt`); files are never moved. Export writes the file as an active panel (the trash mark cleared). Files are **not** exchanged with the web edition.
