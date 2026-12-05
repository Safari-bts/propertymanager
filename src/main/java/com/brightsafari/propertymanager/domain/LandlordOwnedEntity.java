package com.brightsafari.propertymanager.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;

import org.hibernate.annotations.TenantId;

/**
 * Base class for every record that belongs to one landlord.
 *
 * <p>{@link TenantId} makes Hibernate (a) add {@code landlord_id = :current} to every query on these
 * entities and (b) fill in {@code landlord_id} automatically on insert, using
 * {@link com.brightsafari.propertymanager.account.CurrentLandlordResolver}. Application code never sets it.
 * ("Tenant" here is Hibernate's word for a SaaS customer, i.e. a landlord, not a renter.)
 */
@MappedSuperclass
public abstract class LandlordOwnedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @TenantId
    @Column(name = "landlord_id", nullable = false, updatable = false)
    private Long landlordId;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private Instant updatedAt;

    public Long getId() { return id; }

    public Long getLandlordId() { return landlordId; }

    public Instant getCreatedAt() { return createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }

    /** True when this record belongs to the given landlord. Used as a second check after loading by id. */
    public boolean isOwnedBy(Long landlord) {
        return landlordId != null && landlordId.equals(landlord);
    }
}
