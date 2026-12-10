package com.brightsafari.propertymanager.bills;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BillRepository extends JpaRepository<Bill, Long> {

    /** Soonest due first; paid one-off bills last. */
    @Query("select b from Bill b left join fetch b.property order by b.nextDueOn nulls last, b.id")
    List<Bill> findAllWithProperty();

    @Query("select b from Bill b left join fetch b.property where b.id = :id")
    Optional<Bill> findWithProperty(@Param("id") Long id);

    /** Locked, so two quick clicks on "Mark paid" can't record two payments. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Bill b where b.id = :id")
    Optional<Bill> findForUpdate(@Param("id") Long id);
}
