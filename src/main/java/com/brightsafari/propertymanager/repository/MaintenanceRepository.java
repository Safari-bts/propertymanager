package com.brightsafari.propertymanager.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.brightsafari.propertymanager.domain.MaintenanceRequest;

public interface MaintenanceRepository extends JpaRepository<MaintenanceRequest, Long> {

    @Query("""
            select m from MaintenanceRequest m join fetch m.unit u join fetch u.property left join fetch m.tenant
            order by m.reportedOn desc, m.id desc""")
    List<MaintenanceRequest> findAllWithDetails();

    @Query("""
            select m from MaintenanceRequest m join fetch m.unit u join fetch u.property left join fetch m.tenant
            where m.id = :id""")
    Optional<MaintenanceRequest> findWithDetails(@Param("id") Long id);
}
