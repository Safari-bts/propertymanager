package com.brightsafari.propertymanager.domain;

/** What a rentable space is, in Tanzanian terms. */
public enum SpaceKind {
    /** A room (chumba) in an apartment block or nyumba ya kupanga. */
    ROOM,
    /** A business frame (fremu) in a plaza or along a street. */
    FRAME,
    /** A plot of land (kiwanja, shamba) rented on its own; a piece of land may be split into several. */
    PLOT,
    /** A whole house rented as one; created automatically and never listed separately. */
    WHOLE
}
