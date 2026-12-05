package com.brightsafari.propertymanager.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.brightsafari.propertymanager.domain.SpaceKind;
import com.brightsafari.propertymanager.domain.Unit;

public interface UnitRepository extends JpaRepository<Unit, Long> {

    List<Unit> findByPropertyIdOrderByLabelAsc(Long propertyId);

    List<Unit> findByPropertyId(Long propertyId);

    boolean existsByPropertyIdAndLabelIgnoreCase(Long propertyId, String label);

    boolean existsByPropertyIdAndLabelIgnoreCaseAndIdNot(Long propertyId, String label, Long id);

    long countByPropertyIdAndKindNot(Long propertyId, SpaceKind kind);

    /** All spaces with their property, for pickers and occupancy. */
    @Query("select u from Unit u join fetch u.property p order by p.name, u.label")
    List<Unit> findAllWithProperty();
}
