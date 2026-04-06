package org.example.toss_payment.domain.payment.dto.response;

import lombok.Getter;
import org.example.toss_payment.domain.payment.enums.PaymentStatus;

import java.math.BigDecimal;

@Getter
public class CancelResponse {

    private final String orderId;
    private final String status;
    private final BigDecimal cancelAmount;
    private final BigDecimal remainingAmount;

    public CancelResponse(String orderId, PaymentStatus status,
                          BigDecimal cancelAmount, BigDecimal remainingAmount) {
        this.orderId = orderId;
        this.status = status.name();
        this.cancelAmount = cancelAmount;
        this.remainingAmount = remainingAmount;
    }
}
