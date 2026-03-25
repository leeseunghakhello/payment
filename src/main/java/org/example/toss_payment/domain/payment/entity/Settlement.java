package org.example.toss_payment.domain.payment.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
public class Settlement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long paymentId;

    private BigDecimal totalAmount;

    private BigDecimal cancelAmount;

    private BigDecimal netAmount;

    protected Settlement() {}

    public Settlement(Long paymentId, BigDecimal totalAmount, BigDecimal cancelAmount) {
        this.paymentId = paymentId;
        this.totalAmount = totalAmount;
        this.cancelAmount = cancelAmount;
        this.netAmount = totalAmount.subtract(cancelAmount);
    }

    public void updateCancel(BigDecimal cancelAmount) {
        this.cancelAmount = cancelAmount;
        this.netAmount = this.totalAmount.subtract(cancelAmount);
    }
}