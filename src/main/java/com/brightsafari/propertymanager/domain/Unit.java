package com.brightsafari.propertymanager.domain;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A rentable space inside a property: a flat, room or shop. */
@Entity
@Table(name = "units")
public class Unit extends LandlordOwnedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "property_id", nullable = false, updatable = false)
    private Property property;

    @Column(nullable = false, length = 40)
    private String label;

    @JdbcTypeCode(SqlTypes.TINYINT) // column is TINYINT
    private Integer bedrooms;

    @Column(name = "default_rent", precision = 14, scale = 2)
    private BigDecimal defaultRent;

    protected Unit() {}

    public Unit(Property property, String label, Integer bedrooms, BigDecimal defaultRent) {
        this.property = property;
        update(label, bedrooms, defaultRent);
    }

    public final void update(String label, Integer bedrooms, BigDecimal defaultRent) {
        this.label = label;
        this.bedrooms = bedrooms;
        this.defaultRent = defaultRent;
    }

    public Property getProperty() { return property; }
    public String getLabel() { return label; }
    public Integer getBedrooms() { return bedrooms; }
    public BigDecimal getDefaultRent() { return defaultRent; }
}
