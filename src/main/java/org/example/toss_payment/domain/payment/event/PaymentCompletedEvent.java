package org.example.toss_payment.domain.payment.event;

import lombok.Getter;

import java.math.BigDecimal;

@Getter
public class PaymentCompletedEvent {

    private final Long paymentId;
    private final BigDecimal amount;
    private final Long eventLogId;


    public PaymentCompletedEvent(Long paymentId, BigDecimal amount, Long eventLogId) {
        this.paymentId = paymentId;
        this.amount = amount;
        this.eventLogId = eventLogId;
    }
}