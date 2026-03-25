package org.example.toss_payment.domain.payment.dto.request;

import java.math.BigDecimal;

public class CancelRequest {

    private BigDecimal cancelAmount;
    private String reason;

    public CancelRequest(BigDecimal cancelAmount, String reason) {
        this.cancelAmount = cancelAmount;
        this.reason = reason;
    }

    public BigDecimal getCancelAmount() {
        return cancelAmount;
    }

    public String getReason() {
        return reason;
    }
}