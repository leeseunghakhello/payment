package org.example.toss_payment.domain.payment.client;

import lombok.RequiredArgsConstructor;
import org.example.toss_payment.core.api.ErrorCode;
import org.example.toss_payment.core.exception.WebException;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.math.BigDecimal;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class PaymentClient {

    private final WebClient paymentWebClient;

    public String requestPayment(String orderId, BigDecimal amount) {
        Map response = paymentWebClient.post()
                .uri("/mock/pay")
                .bodyValue(Map.of("orderId", orderId, "amount", amount))
                .retrieve()
                .bodyToMono(Map.class)
                .block();

        if (response == null || response.get("paymentKey") == null) {
            throw new WebException(ErrorCode.INTERNAL_SERVER_ERROR, "결제 응답이 올바르지 않습니다.");
        }
        return (String) response.get("paymentKey");
    }

    public void cancelPayment(String paymentKey) {
        var response = paymentWebClient.post()
                .uri("/mock/cancel")
                .bodyValue(Map.of("paymentKey", paymentKey))
                .retrieve()
                .toBodilessEntity()
                .block();

        if (response == null || !response.getStatusCode().is2xxSuccessful()) {
            throw new WebException(ErrorCode.INTERNAL_SERVER_ERROR, "취소 응답이 올바르지 않습니다.");
        }
    }
}
