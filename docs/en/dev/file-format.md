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

`formatVersion` is currently **1**, and version 1 is **frozen**: it is the exchange format with the web edition, so it is no longer changed in place.

- **Every change of the format** (a field added, removed, renamed, re-scaled, or a changed meaning) **bumps `formatVersion`** — the reader rejects unknown properties, so a new file must never be misread by an old build, nor an old one by a new build.
- A missing, invalid or older version → "unsupported version"; a **greater** version → a distinct "created by a newer version" error. Nothing is ever loaded on a best-effort basis.
- Older versions will go through a single migration hook when version 2 exists.

## Metadata, trash and exchange

The trash state lives in the panel file (`trashedAt`); files are never moved. Export writes the file as an active panel (the trash mark cleared).

### Exchange with the web edition

Format version 1 is shared with the web edition: a panel exported from the web edition opens in the desktop application (import) and a panel exported here opens in the web edition. The envelope is the same (`formatVersion`, `id`, `name`, `createdAt`, `updatedAt`, `content`); the web edition writes no `trashedAt`, its timestamps are UTC with whole seconds and a trailing `Z`, and the reader here accepts only that form (`yyyy-MM-ddTHH:mm:ssZ`, optionally with an all-zero fraction such as `.000`), like the web edition. The web import gives the panel and every item in it new ids, adds a suffix to a name that is already taken, and accepts a file of at most **6 MiB**; the web export needs a saved panel in the current drawing layout. Any change of the format bumps `formatVersion` on both sides.

### Bundle (zip)

Bulk exchange with the web edition uses a `.zip` whose entries are ordinary panel files (format v1, exactly what single export writes) at the archive root, named `<sanitised panel name>.json` (UTF-8 entry names; default archive name `electrical-panels-<YYYY-MM-DD>.zip`). Export all writes the active panels only, through a temp file and an atomic move. Import reads every importable entry (see the filter below) as a stream — nothing is extracted to a path derived from an entry name — and imports each with the single-file rules, independently. Limits, enforced by counting the bytes actually read: archive ≤ 50 MiB on disk, ≤ 500 `.json` entries, each entry ≤ 6 MiB uncompressed, ≤ 200 MiB uncompressed in total. A violated limit fails that archive only (the limits are checked in a first pass, before any entry is imported). Entry names (the shared "Bundle entry names" rule, identical in the web edition): from the panel name every control character (Unicode `Cc`) and each of `\ / : * ? " < > | %` becomes `_`; leading dots become `_`; trailing dots and whitespace are cut; the name is cut to at most 200 UTF-8 bytes on a code-point boundary (then trailing dots/whitespace are cut again); an empty result is `panel`; a Windows reserved base name (`CON`, `PRN`, `AUX`, `NUL`, `COM1`–`COM9`, `LPT1`–`LPT9`, case-insensitive) gets a `_` prefix; `.json` is appended. Duplicates are compared after full Unicode lower-casing of the stem and get ` (2)`, ` (3)`, … before `.json`. Implemented by `FileNames.bundleEntryStem`; single-file export and PDF names keep `FileNames.sanitise`. Import filter: only regular-file entries whose name ends in `.json` (case-insensitive) at any depth are imported; an entry is skipped if any path segment other than `.` starts with `.` or equals `__MACOSX`; only STORE and DEFLATE entries are accepted; the reported name is the basename. The streaming reader inflates skipped entries too, and their bytes count towards the 200 MiB total. A failure inside one entry is reported for that entry and the rest are still imported; only archive problems fail the archive. Implementation: `PanelBundle`, `PanelImporter` in `app.electrical.core.storage`.
