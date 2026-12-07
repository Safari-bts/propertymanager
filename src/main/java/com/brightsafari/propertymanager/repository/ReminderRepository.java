package com.brightsafari.propertymanager.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.brightsafari.propertymanager.domain.Reminder;

public interface ReminderRepository extends JpaRepository<Reminder, Long> {

    /** Newest first, with everything the pages show. */
    @Query("""
            select r from Reminder r join fetch r.tenant
            left join fetch r.lease l left join fetch l.unit lu left join fetch lu.property
            left join fetch r.issue i left join fetch i.unit iu left join fetch iu.property
            order by r.createdAt desc, r.id desc""")
    List<Reminder> findAllWithDetails();

    @Query("""
            select r from Reminder r join fetch r.tenant
            left join fetch r.lease l left join fetch l.unit lu left join fetch lu.property
            left join fetch r.issue i left join fetch i.unit iu left join fetch iu.property
            where r.id = :id""")
    Optional<Reminder> findWithDetails(@Param("id") Long id);
}
