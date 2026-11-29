package app.electrical.core.geometry;

import app.electrical.core.model.CableSide;

/** Where a cable wire point sits and which cable it belongs to. */
public record CableWireSpot(Pt pt, CableKind kind, CableSide side, String cableId) {
}
