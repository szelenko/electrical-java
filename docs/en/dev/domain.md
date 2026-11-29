# Domain overview and pointers

The domain of the offline edition is the same as the web edition's (rules, limits, geometry and short-circuit check), without accounts and the server side. Where to look in the code:

| Topic | Where |
|---|---|
| Limits and units (the single place) | `core/.../model/Limits.java` |
| The panel model | `core/.../model/*` (`PanelContent`, `Rail`, `Device`, `Ats`, `Accessory`, `TerminalBlock`, `Busbar`, `Wire`, `Endpoint`) |
| Rules and violation codes | `core/.../validation/PanelValidator.java`; codes and parameters — `shared/fixtures/violation-codes.json` (monorepo) |
| Short-circuit check | `core/.../shortcircuit/ShortCircuitChecker.java` |
| Busbars: coverage and phases | `core/.../model/BusbarCoverage.java`, `BusbarPhases.java`, `core/.../editor/Busbars.java`, `BusbarIssues.java` |
| Drawing geometry (in tenths of a millimetre) | `core/.../geometry/PanelLayout.java`, `Terminals.java`, `Geometry.java` |
| Drawing (primitives shared by screen and PDF) | `core/.../geometry/SchematicArt.java`, `DeviceArt.java`, `AtsArt.java`, `AccessoryArt.java`, `CableArt.java` |
| Editing commands, cascading wire deletion | `core/.../editor/*Commands.java`, `Edit.java` |
| Wire routing | `core/.../editor/Routes.java`, `AutoRoute.java` |
| Default wire colour | `core/.../editor/WireDefaults.java` |
| Contents table | `core/.../summary/*` |
| PDF | `core/.../pdf/*` (geometry, file name), `app/.../export/*` (PDFBox) |

## Key rules

- Limits live in `core`; **the UI does not duplicate them** (no magic numbers in UI code).
- The **short-circuit check** finds only real short circuits (two different sources in one connected group). Other unsafe wiring is not detected: sources have no L/N/PE type. Groups are compared as sets.
- **Structural edits** (reducing poles, deleting an element, block, busbar, cable or cable wire, changing a busbar type, changing ATS or accessory phases) delete the attached wires in one command and report how many; a saved panel never holds a wire whose endpoint does not exist.
- **Drawing** is the same geometry for the screen and the PDF; a wire is drawn verbatim as the polyline "start → bends → end" and renderers never re-route it. Orthogonality is an editor invariant.
- Saving a panel with violations is refused; with a short circuit it is allowed with a warning.

The web edition remains the reference for behaviour: when it changes, the offline edition follows. The detailed domain rules are maintained in the main project, and the `short-circuit-cases.json` fixture checks both implementations the same way.
