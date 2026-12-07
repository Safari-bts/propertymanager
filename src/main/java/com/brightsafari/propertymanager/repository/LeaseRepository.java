package com.brightsafari.propertymanager.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.brightsafari.propertymanager.domain.Lease;
import com.brightsafari.propertymanager.domain.LeaseStatus;

public interface LeaseRepository extends JpaRepository<Lease, Long> {

    @Query("""
            select l from Lease l join fetch l.unit u join fetch u.property join fetch l.tenant
            order by l.status, l.startDate desc""")
    List<Lease> findAllWithDetails();

    @Query("""
            select l from Lease l join fetch l.unit u join fetch u.property join fetch l.tenant
            where l.id = :id""")
    Optional<Lease> findWithDetails(@Param("id") Long id);

    /** Active leases on the spaces of one property, with tenants, for the property page. */
    @Query("select l from Lease l join fetch l.tenant where l.unit.property.id = :propertyId and l.status = com.brightsafari.propertymanager.domain.LeaseStatus.ACTIVE")
    List<Lease> findActiveByProperty(@Param("propertyId") Long propertyId);

    @Query("select l.unit.id from Lease l where l.status = com.brightsafari.propertymanager.domain.LeaseStatus.ACTIVE")
    List<Long> activeUnitIds();

    /** The current lease on one space, with its tenant (at most one is active per space). */
    @Query("select l from Lease l join fetch l.tenant where l.unit.id = :unitId and l.status = com.brightsafari.propertymanager.domain.LeaseStatus.ACTIVE")
    Optional<Lease> findActiveByUnit(@Param("unitId") Long unitId);

    boolean existsByUnitIdAndStatus(Long unitId, LeaseStatus status);

    long countByStatus(LeaseStatus status);

    boolean existsByUnitId(Long unitId);
}
