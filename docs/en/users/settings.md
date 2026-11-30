# Appearance, language, settings

## Language

**Settings → Language**: Українська (default) and English. The whole window is rebuilt at once; unsaved work in the editor is not lost. The language also decides the language of the PDF and of the contents table.

## Updates

**Help → Check for updates…** checks for a new version on demand; the check also runs automatically once a day, and **Settings → Check for updates automatically** switches that off. See [Updates](updates.md).

## Help menu

**Help → GitHub repository** opens the project page in the browser; **Help → About** shows the version, the licence and the repository link.

### Documentation

**Help → Documentation** (or `F1` on any screen) opens this documentation in your default browser, in the current language of the application. The documentation is bundled with the application as a static copy, so it **works without a network connection**; if it is missing from your installation, a message shows the expected path.

**On Linux** the browser (especially a snap or Flatpak one) often cannot read the installation folder or an AppImage, so on the first use of each version the documentation is copied to `~/Electrical/docs/<version>/` and opened from there. The copy is made once, older versions' folders are removed automatically, and the folder is safe to delete — it is created again on the next use of Help. On Windows and macOS the files are opened in place. The search box works offline too.

## Appearance (themes)

The **Settings → Appearance** submenu:

![The Appearance menu](../../images/en/appearance-menu.png){ loading=lazy }

- **Mode**: **Light**, **Dark**, **System** (follows the OS theme).
- **Palette**: **Blue**, **Green**, **Orange**, **Violet** (the accent colour).

Together these are eight themes. Only the "chrome" of the diagram changes (sheet background, rails, device bodies, captions, highlights). **Wire colours, the green-yellow dash and the short-circuit halo** do not depend on the theme; the casing of an energised wire (see [Wires](wires.md)) is light in the dark theme and dark in the light theme. The PDF is always light.

![The editor in the dark theme](../../images/en/editor-dark.png){ loading=lazy }

![The panel list in the dark theme](../../images/en/panel-list-dark.png){ loading=lazy }

## What is remembered

`settings.properties` in the [data folder](installation.md#where-the-data-is) stores: mode and palette, language, the phase mode of the add dialog (1 or 3), the size of the add-element dialog and the translucent mode. These are application settings, not panel data: they do not go into a panel file. A missing or damaged settings file simply means the defaults.
