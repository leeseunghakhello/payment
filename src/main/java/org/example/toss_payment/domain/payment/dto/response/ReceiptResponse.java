package org.example.toss_payment.domain.payment.dto.response;

import lombok.Getter;

import java.math.BigDecimal;

@Getter
public class ReceiptResponse {

    private String type;
    private BigDecimal amount;
    private String status;

    public ReceiptResponse(String type, BigDecimal amount, String status) {
        this.type = type;
        this.amount = amount;
        this.status = status;
    }
}