package org.example.toss_payment.domain.payment.dto.request;

import java.math.BigDecimal;

public class PaymentRequest {

    private String orderId;
    private BigDecimal amount;

    public PaymentRequest(String orderId, BigDecimal amount) {
        this.orderId = orderId;
        this.amount = amount;
    }

    public String getOrderId() {
        return orderId;
    }

    public BigDecimal getAmount() {
        return amount;
    }
}