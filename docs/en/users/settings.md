# Appearance, language, settings

## Language

The **Language** drop-down in the top bar: Українська (default) and English. The whole window is rebuilt at once; unsaved work in the editor is not lost. The language also decides the language of the PDF and of the contents table.

## Appearance (themes)

The palette button in the top bar opens the **Appearance** menu:

![The Appearance menu](../../images/en/appearance-menu.png){ loading=lazy }

- **Mode**: **Light**, **Dark**, **System** (follows the OS theme).
- **Palette**: **Blue**, **Green**, **Orange**, **Violet** (the accent colour).

Together these are eight themes. Only the "chrome" of the diagram changes (sheet background, rails, device bodies, captions, highlights). **Wire colours, the green-yellow dash and the short-circuit halo** do not depend on the theme; in the dark theme every wire gets a thin light casing. The PDF is always light.

![The editor in the dark theme](../../images/en/editor-dark.png){ loading=lazy }

![The panel list in the dark theme](../../images/en/panel-list-dark.png){ loading=lazy }

## What is remembered

`settings.properties` in the [data folder](installation.md#where-the-data-is) stores: mode and palette, language, the phase mode of the add dialog (1 or 3) and the translucent mode. These are application settings, not panel data: they do not go into a panel file. A missing or damaged settings file simply means the defaults.
