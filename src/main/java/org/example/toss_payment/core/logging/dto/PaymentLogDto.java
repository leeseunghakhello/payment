package org.example.toss_payment.core.logging.dto;

import lombok.*;

@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class PaymentLogDto {
    @Builder.Default private String logType = "payment";
    private String orderId;
    private String amount;
    private String paymentKey;
    private String status;
    private String message;
}