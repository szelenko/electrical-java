# Terminal blocks

A terminal block is a **bar**: all its contacts are electrically joined. It can serve any line (phase, N, PE) — the potential comes only from what is wired to it. A block has a colour (grey by default or one of the six wire colours) and a name (up to 16 characters). A green-yellow block has a green body with a thin yellow dashed frame inside the body (it never extends beyond it).

## A block on a rail

Stands on a DIN rail, always **1 module** wide, with 1 to 12 contacts in a column. Each contact can be wired from the left or from the right.

![Rail block properties](../../images/en/props-block-rail.png){ width=300 loading=lazy }

Added with the **Terminal block** card (a new one has 2 contacts). The form: **Name**, **Colour**, **Number of terminals**, **Delete terminal block**.

## A block in a terminal row

Besides the rails a panel has two **terminal rows** — top and bottom. Each row is a separate band over the full rail width; it is always there (even when empty) and does not depend on the cables. A row block has 1 to 60 contacts; its width is `ceil(contacts / 2)` modules and is computed automatically. Its position is any whole number of modules from the rail start; blocks in a row do not overlap and fit in the rail width; a row holds up to 60 blocks. Each contact is wired from the top or from the bottom.

![Row block properties](../../images/en/props-block-row.png){ width=300 loading=lazy }

Added with the **Top-row terminals** and **Bottom-row terminals** cards. The form: **Name**, **Colour**, **Number of terminals**, a width hint, the **Move to the bottom / top row** button and **Delete terminal block**.

## Moving between rows

A block can be dragged from one row to the other (it takes the drop place) or moved with the button in the form: then it keeps its position if that is free, otherwise it takes the nearest free one. Wires stay attached. The action is refused if the target row has no room or already holds 60 blocks. A row block cannot be moved onto a rail and vice versa.

On the diagram the bottom terminal row with the "N" block (blue) is visible below the rails:

![Terminal blocks on the diagram](../../images/en/editor.png){ loading=lazy }
