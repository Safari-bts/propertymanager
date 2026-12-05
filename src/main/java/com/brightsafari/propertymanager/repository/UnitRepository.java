package com.brightsafari.propertymanager.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.brightsafari.propertymanager.domain.Unit;

public interface UnitRepository extends JpaRepository<Unit, Long> {

    List<Unit> findByPropertyIdOrderByLabelAsc(Long propertyId);

    boolean existsByPropertyIdAndLabelIgnoreCase(Long propertyId, String label);

    boolean existsByPropertyIdAndLabelIgnoreCaseAndIdNot(Long propertyId, String label, Long id);
}
