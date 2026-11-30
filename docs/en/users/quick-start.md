# Quick start: a first panel in 5 minutes

We will build the simplest panel: one input cable, a breaker and a socket.

## 1. Create a panel

Choose **File → New panel…** (`Ctrl+N`), enter a name (for example "Garage") and confirm. The panel opens in the editor right away. A new panel already has one input cable: 230 V, 50 Hz, 4 mm², two wires — brown and blue.

![The panel list](../../images/en/panel-list.png){ loading=lazy }

## 2. Add a DIN rail

Press **Rail** on the toolbar. The rail appears below the input cable. New elements go onto the selected rail (or the first one when nothing is selected).

## 3. Add devices

Press the green **+** button (Add element). In the dialog choose the **Breaker** card — it appears in the first free place of the rail. Add a **Socket** the same way (group "Loads").

![The add element dialog](../../images/en/add-element.png){ width=380 loading=lazy }

## 4. Add an output cable

Press **Output cable**. It appears at the bottom of the diagram; by default it has two wires (brown and blue) and the load "Socket". Its description is set in the properties panel on the right.

## 5. Connect with wires

1. Click a terminal — for example a wire of the input cable (the small circle on its lower edge). A wire starts.
2. Click on free space of the canvas if you want bends. `Backspace` or `Ctrl+Z` removes the last bend, `Esc` cancels the wire.
3. Click the destination terminal — the breaker input. The wire is done.

Connect: input cable → breaker input, breaker output → wire of the output cable. The colour of a new wire comes from the starting terminal (the colour of the cable wire).

![A wire being drawn](../../images/en/wire-drawing.png){ loading=lazy }

Below the diagram you can see whether there are short circuits: "No short circuits found".

## 6. Save

Choose **File → Save** (`Ctrl+S`; enabled while there are unsaved changes). The panel is written to a file in the data folder. If the panel has errors the save is refused and the errors are listed under the diagram. Short circuits do not prevent saving, but the program warns you.

## 7. Export a PDF

Press **Export PDF**, choose the paper and orientation, then **Export** and pick a file. Details: [PDF export](pdf-export.md).

Next: [editor overview](editor.md).
