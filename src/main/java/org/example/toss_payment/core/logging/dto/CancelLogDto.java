package org.example.toss_payment.core.logging.dto;

import lombok.*;

@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class CancelLogDto {
    @Builder.Default private String logType = "cancel";
    private String orderId;
    private String cancelAmount;
    private String remainingAmount;
    private String message;
}