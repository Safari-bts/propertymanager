package com.brightsafari.propertymanager.domain;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A rentable space inside a property: a room, a business frame, or (for a house rented as one)
 * the whole house. Stored in the {@code units} table.
 */
@Entity
@Table(name = "units")
public class Unit extends LandlordOwnedEntity {

    /** Label used for the automatic space of a whole house. */
    public static final String WHOLE_LABEL = "HOUSE";

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "property_id", nullable = false, updatable = false)
    private Property property;

    @Column(nullable = false, length = 40)
    private String label;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private SpaceKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "room_type", length = 20)
    private RoomType roomType;

    @JdbcTypeCode(SqlTypes.SMALLINT) // column is SMALLINT
    private Integer bedrooms;

    @Column(name = "size_sqm", precision = 7, scale = 1)
    private BigDecimal sizeSqm;

    @Column(name = "default_rent", precision = 14, scale = 2)
    private BigDecimal defaultRent;

    protected Unit() {}

    public Unit(Property property, String label, SpaceKind kind) {
        this.property = property;
        this.label = label;
        this.kind = kind;
    }

    /** Updates the details; fields that do not apply to the kind are cleared. */
    public final void update(String label, SpaceKind kind, RoomType roomType, Integer bedrooms,
                             BigDecimal sizeSqm, BigDecimal defaultRent) {
        this.label = label;
        this.kind = kind;
        this.roomType = kind == SpaceKind.ROOM ? roomType : null;
        this.bedrooms = kind == SpaceKind.WHOLE ? bedrooms : null;
        this.sizeSqm = kind == SpaceKind.FRAME || kind == SpaceKind.PLOT ? sizeSqm : null;
        this.defaultRent = defaultRent;
    }

    public Property getProperty() { return property; }
    public String getLabel() { return label; }
    public SpaceKind getKind() { return kind; }
    public RoomType getRoomType() { return roomType; }
    public Integer getBedrooms() { return bedrooms; }
    public BigDecimal getSizeSqm() { return sizeSqm; }
    public BigDecimal getDefaultRent() { return defaultRent; }

    public boolean isWhole() {
        return kind == SpaceKind.WHOLE;
    }

    /** "Mbezi Heights · A1", or just the house name for a whole house. Needs the property loaded. */
    public String getDisplayName() {
        return isWhole() ? property.getName() : property.getName() + " · " + label;
    }
}
