package app.electrical.core.model;

/** An element mounted on a rail: a device, an ATS or an accessory. */
public sealed interface Element extends RailItem permits Device, Ats, Accessory {

    String label();

    String marking();

    boolean sidesSwapped();
}
