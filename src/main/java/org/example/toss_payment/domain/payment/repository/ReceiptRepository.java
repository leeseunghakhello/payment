package org.example.toss_payment.domain.payment.repository;

import org.example.toss_payment.domain.payment.entity.Receipt;
import org.example.toss_payment.domain.payment.enums.ReceiptType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReceiptRepository extends JpaRepository<Receipt, Long> {

    List<Receipt> findByPaymentId(Long paymentId);

    boolean existsByPaymentIdAndType(Long paymentId, ReceiptType receiptType);
    boolean existsByEventLogId(Long eventLogId);

}