# Electrical: electrical panel builder

**Electrical** is an offline desktop application for assembling the schematic of an electrical panel (switchboard): DIN rails, devices, terminal blocks, busbars, cables and wires. It checks the schematic for short circuits, stores panels as files on your computer and produces a PDF with the drawing and a contents table.

![The panel editor](../images/en/editor.png){ loading=lazy }

## What it is

- **Self-contained.** No server, no database and no installed Java: the distribution bundles its own runtime. The only network use is the optional [update check](users/updates.md).
- **Single user.** There is no registration or login. Panels live in the data folder of your user account.
- **File format shared with the web edition.** Each panel is one JSON file ([format](dev/file-format.md)).
- **Ukrainian and English.** The language can be switched at any time in the top bar.
- **Light and dark themes**, four accent palettes.

### Relation to the web edition

There is also a web edition of the builder (a browser client and a server with user accounts). The offline edition implements the same domain — the same devices, limits, short-circuit check and drawing — but without registration, login, two-factor authentication and server synchronisation. Both editions use the same panel file format ([format](dev/file-format.md#exchange-with-the-web-edition)): a panel exported from the web edition opens in the desktop application, and the other way round.

## Where to start

| Goal | Page |
|---|---|
| Install the application | [Installation](users/installation.md) |
| Build a first panel in 5 minutes | [Quick start](users/quick-start.md) |
| Understand the editor | [Editor overview](users/editor.md) |
| Find a shortcut | [Keyboard shortcuts](users/shortcuts.md) |
| Solve a problem | [FAQ and troubleshooting](users/faq.md) |
| Build from source | [For developers](dev/architecture.md) |

License: [PolyForm Noncommercial 1.0.0](license.md).

Source code and ready-made builds: [github.com/szelenko/electrical-java](https://github.com/szelenko/electrical-java).
