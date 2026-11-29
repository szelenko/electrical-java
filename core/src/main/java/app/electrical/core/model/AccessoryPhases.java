package app.electrical.core.model;

/**
 * The {@code phases} setting of an accessory: {@link #ONE} or {@link #THREE} for a surge protector and a lamp,
 * {@link #NONE} for a socket (which has no such setting).
 */
public enum AccessoryPhases {
    NONE,
    ONE,
    THREE
}
