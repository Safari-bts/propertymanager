package com.brightsafari.propertymanager.domain;

import java.util.List;

public enum PropertyType {
    APARTMENT(List.of(SpaceKind.ROOM)),
    HOUSE(List.of(SpaceKind.WHOLE)),
    COMMERCIAL(List.of(SpaceKind.FRAME)),
    MIXED(List.of(SpaceKind.ROOM, SpaceKind.FRAME)),
    /** Land rented out by the plot: a farm, a parking yard, a spot for a kiosk or billboard. */
    LAND(List.of(SpaceKind.PLOT));

    private final List<SpaceKind> kinds;

    PropertyType(List<SpaceKind> kinds) {
        this.kinds = kinds;
    }

    /** The kinds of space this type of property is divided into. */
    public List<SpaceKind> kinds() {
        return kinds;
    }

    /** A whole house is rented as one: no rooms or frames section. */
    public boolean isWhole() {
        return this == HOUSE;
    }
}
