package com.brightsafari.propertymanager.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** A building or plot the landlord rents out. Contains units. */
@Entity
@Table(name = "properties")
public class Property extends LandlordOwnedEntity {

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false)
    private String address;

    @Column(length = 80)
    private String city;

    @Enumerated(EnumType.STRING)
    @Column(name = "property_type", nullable = false, length = 20)
    private PropertyType type;

    protected Property() {}

    public Property(String name, String address, String city, PropertyType type) {
        update(name, address, city, type);
    }

    public final void update(String name, String address, String city, PropertyType type) {
        this.name = name;
        this.address = address;
        this.city = city;
        this.type = type;
    }

    public String getName() { return name; }
    public String getAddress() { return address; }
    public String getCity() { return city; }
    public PropertyType getType() { return type; }
}
