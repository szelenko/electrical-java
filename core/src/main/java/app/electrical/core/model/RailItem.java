package app.electrical.core.model;

/** Something mounted on a rail: an element or a terminal block. Occupies whole modules. */
public sealed interface RailItem permits Element, TerminalBlock {

    String id();

    int offsetModules();

    int widthModules();
}
