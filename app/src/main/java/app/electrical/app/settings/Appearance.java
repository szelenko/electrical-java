package app.electrical.app.settings;

import app.electrical.core.geometry.SchematicPalette;
import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.ObjectBinding;
import javafx.beans.property.ObjectProperty;
import javafx.collections.ListChangeListener;
import javafx.scene.Parent;
import javafx.scene.paint.Color;
import javafx.stage.Window;

/**
 * Applies the chosen theme: the 8 web themes are AtlantaFX Primer light/dark with the accent colour of the
 * palette set as CSS variables on the root. {@link #darkProperty()} follows the system when the mode is
 * {@code SYSTEM}; {@link #schematicPalette()} is the matching schematic chrome for the drawing.
 */
public final class Appearance {

    private final ObjectProperty<ThemeChoice> choice;
    private final BooleanBinding dark;
    private final ObjectBinding<SchematicPalette> schematicPalette;

    public Appearance(ObjectProperty<ThemeChoice> choice) {
        this.choice = choice;
        var systemScheme = Platform.getPreferences().colorSchemeProperty();
        dark = Bindings.createBooleanBinding(() -> switch (choice.get().mode()) {
            case LIGHT -> false;
            case DARK -> true;
            case SYSTEM -> systemScheme.get() == ColorScheme.DARK;
        }, choice, systemScheme);
        schematicPalette = Bindings.createObjectBinding(() -> SchematicPalette.of(dark.get()), dark);
    }

    public ObjectProperty<ThemeChoice> choiceProperty() {
        return choice;
    }

    public BooleanBinding darkProperty() {
        return dark;
    }

    /** The schematic chrome colours of the active theme (light or dark). */
    public ObjectBinding<SchematicPalette> schematicPalette() {
        return schematicPalette;
    }

    /**
     * Applies the theme now and whenever it changes. {@code root} and the root of every other window (dialogs,
     * alerts, pop-ups of the application, now or opened later) receive the accent variables and the theme class.
     */
    public void attach(Parent root) {
        Runnable apply = this::applyToAllWindows;
        choice.addListener(o -> apply.run());
        dark.addListener(o -> apply.run());
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(this::follow);
            }
        });
        Window.getWindows().forEach(this::follow);
        apply(root);
        applyToAllWindows();
    }

    private void applyToAllWindows() {
        Window.getWindows().forEach(window -> {
            if (window.getScene() != null) {
                apply(window.getScene().getRoot());
            }
        });
    }

    /** A window gets the theme when it gets its scene (a dialog's scene exists only once it is shown). */
    private void follow(Window window) {
        window.sceneProperty().addListener((o, was, now) -> {
            if (now != null) {
                apply(now.getRoot());
                now.rootProperty().addListener((r, oldRoot, newRoot) -> apply(newRoot));
            }
        });
        if (window.getScene() != null) {
            apply(window.getScene().getRoot());
        }
    }

    private void apply(Parent root) {
        boolean isDark = dark.get();
        String accent = choice.get().palette().accent(isDark);
        Application.setUserAgentStylesheet(
                (isDark ? new PrimerDark() : new PrimerLight()).getUserAgentStylesheet());
        root.setStyle("-color-accent-fg: " + accent + "; -color-accent-emphasis: " + accent
                + "; -color-accent-muted: " + translucent(accent, 0.4)
                + "; -color-accent-subtle: " + translucent(accent, 0.12) + ";");
        root.getStyleClass().removeAll("theme-dark", "theme-light");
        root.getStyleClass().add(isDark ? "theme-dark" : "theme-light");
    }

    private static String translucent(String hex, double alpha) {
        Color colour = Color.web(hex);
        return "rgba(" + Math.round(colour.getRed() * 255) + ", " + Math.round(colour.getGreen() * 255) + ", "
                + Math.round(colour.getBlue() * 255) + ", " + alpha + ")";
    }
}
