package org.example.toss_payment.domain.payment.event;

import lombok.Getter;

import java.math.BigDecimal;

@Getter
public class PaymentCanceledEvent {

    private final Long paymentId;
    private final BigDecimal cancelAmount;
    private final BigDecimal totalAmount;
    private final boolean fullCancel;

    public PaymentCanceledEvent(Long paymentId, BigDecimal cancelAmount,
                                BigDecimal totalAmount, boolean fullCancel) {
        this.paymentId = paymentId;
        this.cancelAmount = cancelAmount;
        this.totalAmount = totalAmount;
        this.fullCancel = fullCancel;
    }
}
