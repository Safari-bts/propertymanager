package com.brightsafari.propertymanager.bills;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BillPaymentRepository extends JpaRepository<BillPayment, Long> {

    List<BillPayment> findByBillIdOrderByIdDesc(Long billId);

    Optional<BillPayment> findFirstByBillIdOrderByIdDesc(Long billId);
}
