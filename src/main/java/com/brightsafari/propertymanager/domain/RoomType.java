package com.brightsafari.propertymanager.domain;

/** How rooms are advertised and priced in Tanzania. */
public enum RoomType {
    /** Chumba singo: one room, shared toilet. */
    SINGLE,
    /** Self-contained / master: room with its own toilet. */
    SELF_CONTAINED,
    /** Chumba na sebule: room plus sitting room. */
    ROOM_SITTING,
    /** A full flat with several bedrooms. */
    FLAT
}
