package org.example.toss_payment.domain.payment.repository;

import org.example.toss_payment.domain.payment.entity.PaymentCancel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.List;

public interface PaymentCancelRepository extends JpaRepository<PaymentCancel, Long> {

    List<PaymentCancel> findByPaymentId(Long paymentId);

    @Query("select coalesce(sum(c.cancelAmount), 0) from PaymentCancel c where c.paymentId = :paymentId")
    BigDecimal sumCancelAmount(Long paymentId);
}