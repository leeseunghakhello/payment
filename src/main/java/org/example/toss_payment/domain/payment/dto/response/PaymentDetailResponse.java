package org.example.toss_payment.domain.payment.dto.response;

import lombok.Getter;

import java.math.BigDecimal;
import java.util.List;

@Getter
public class PaymentDetailResponse {

    private String orderId;
    private String status;
    private BigDecimal amount;
    private BigDecimal remainingAmount;
    private List<CancelHistory> cancels;

    public PaymentDetailResponse(String orderId,
                                 String status,
                                 BigDecimal amount,
                                 BigDecimal remainingAmount,
                                 List<CancelHistory> cancels) {
        this.orderId = orderId;
        this.status = status;
        this.amount = amount;
        this.remainingAmount = remainingAmount;
        this.cancels = cancels;
    }

    @Getter
    public static class CancelHistory {

        private BigDecimal amount;
        private String reason;

        public CancelHistory(BigDecimal amount, String reason) {
            this.amount = amount;
            this.reason = reason;
        }
    }
}