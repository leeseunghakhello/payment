package org.example.toss_payment.domain.payment.entity;

import jakarta.persistence.*;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Entity
public class PaymentCancel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long paymentId;

    private BigDecimal cancelAmount;

    private String reason;

    private LocalDateTime createdAt;

    protected PaymentCancel() {}

    public PaymentCancel(Long paymentId, BigDecimal cancelAmount, String reason) {
        this.paymentId = paymentId;
        this.cancelAmount = cancelAmount;
        this.reason = reason;
        this.createdAt = LocalDateTime.now();
    }

    public BigDecimal getCancelAmount() {
        return cancelAmount;
    }
}