# PDF export

The **Export PDF** button in the editor header produces the file **locally**, with no network.

![The export dialog](../../images/en/export-dialog.png){ width=420 loading=lazy }

## Options

- **Paper**: A4 or A3.
- **Orientation**: portrait or landscape.
- **Drawing scale**: "Drawing scale on A4: ≈ 1:N" ("on A3" when A3 is selected) updates as you change the options.
- If on A4 the drawing would print smaller than 1:4, the dialog pre-selects **A3** itself and shows the hint "A3 is selected: on A4 the drawing would print smaller than 1:4". You may change it.

After **Export**, pick a file (`<panel name>_<dd-mm-yyyy_HH-mm>.pdf` is suggested). If the file exists and `.pdf` had to be appended to the name, the program asks before replacing. The file is written through a temporary file and atomically; a progress indicator is shown while it is produced, and quitting the application waits for the write to finish.

## Saved state only

The PDF contains the **saved** version of the panel. If there are unsaved changes, the dialog warns and offers **Save and export** or **Export the saved version**. A saved panel with errors is not exported (the dialog says why); short circuits do not prevent it and are marked on the drawing.

## What is in the document

1. **The first page** — the diagram as vectors, fitted to the printable area; always **light**, whatever the application theme; energised wires have the casing (dark in the PDF); short circuits are marked with the halo.
2. **Contents table pages** — the same text as the "Contents table" in the editor, in the interface language; so a document is always in one language. A cell is cut to 500 characters ("…"), a row has up to 10 cells, a row taller than a page is split between pages.
3. **A stamp** on every page: the panel name, the export date, the number of short circuits (when there are any), "Page X of Y".

Numbers follow the language ("2,5 мм²" in Ukrainian).

## Fonts and symbols

The file embeds Noto Sans (regular and bold) and small subsets of Noto Sans Math and Noto Sans Symbols 2 for arrows and mathematical signs. A character that none of them has (emoji, right-to-left scripts, many other scripts) is printed as **`?`**; control characters and line breaks in text become a space.
