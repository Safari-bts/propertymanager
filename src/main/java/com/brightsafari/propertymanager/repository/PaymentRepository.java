package com.brightsafari.propertymanager.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.brightsafari.propertymanager.domain.Payment;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    record LeaseTotal(Long leaseId, BigDecimal total) {}

    /** Total received per lease, in one query (used to work out every lease's standing). */
    @Query("""
            select new com.brightsafari.propertymanager.repository.PaymentRepository$LeaseTotal(p.lease.id, sum(p.amount))
            from Payment p group by p.lease.id""")
    List<LeaseTotal> totalsByLease();

    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.lease.id = :leaseId")
    BigDecimal totalForLease(@Param("leaseId") Long leaseId);

    List<Payment> findByLeaseIdOrderByPaidOnDescIdDesc(Long leaseId);

    @Query("""
            select p from Payment p join fetch p.lease l join fetch l.unit u join fetch u.property join fetch l.tenant
            order by p.paidOn desc, p.id desc""")
    List<Payment> findAllWithDetails();

    @Query("""
            select p from Payment p join fetch p.lease l join fetch l.unit u join fetch u.property join fetch l.tenant
            where p.paidOn >= :from order by p.paidOn desc, p.id desc""")
    List<Payment> findSince(@Param("from") LocalDate from);
}
