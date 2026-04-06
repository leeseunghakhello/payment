package org.example.toss_payment.domain.payment.client;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import lombok.RequiredArgsConstructor;
import org.example.toss_payment.core.api.ErrorCode;
import org.example.toss_payment.core.exception.WebException;
import org.example.toss_payment.core.logging.LoggingBean;
import org.example.toss_payment.core.logging.dto.PaymentLogDto;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Component
@RequiredArgsConstructor
public class PaymentClient {

    private final WebClient paymentWebClient;

    private final LoggingBean loggingBean;

    @Retry(name = "paymentRetry")
    @CircuitBreaker(name = "paymentCircuitBreaker", fallbackMethod = "fallback")
    @TimeLimiter(name = "paymentTimeLimiter")
    public CompletableFuture<String> requestPayment(String orderId, String amount) {

        loggingBean.info(PaymentLogDto.builder()
                .orderId(orderId).amount(amount).message("[MOCK API REQUEST]").build());

        return paymentWebClient.post()
                .uri("/mock/pay")
                .bodyValue(Map.of(
                        "orderId", orderId,
                        "amount", amount
                ))
                .retrieve()
                .bodyToMono(Map.class)
                .map(response -> {
                    if (response == null || response.get("paymentKey") == null) {
                        throw new WebException(
                                ErrorCode.INTERNAL_SERVER_ERROR,
                                "결제 응답 값이 올바르지 않습니다."
                        );                    }

                    String paymentKey = (String) response.get("paymentKey");

                    loggingBean.info(PaymentLogDto.builder()
                            .orderId(orderId)
                            .paymentKey(paymentKey.substring(0, 4) + "****")
                            .message("[MOCK API SUCCESS]")
                            .build());

                    return paymentKey;
                })
                .toFuture();
    }

    @Retry(name = "paymentRetry")
    public void cancelPayment(String paymentKey) {

        try {
            loggingBean.info(PaymentLogDto.builder().paymentKey(paymentKey).message("[COMPENSATION CANCEL REQUEST]").build());

            paymentWebClient.post()
                    .uri("/mock/cancel")
                    .bodyValue(Map.of("paymentKey", paymentKey))
                    .retrieve()
                    .toBodilessEntity()
                    .block();

            loggingBean.info(PaymentLogDto.builder().paymentKey(paymentKey).message("[COMPENSATION CANCEL SUCCESS]").build());

        } catch (Exception e) {
            loggingBean.error(PaymentLogDto.builder()
                    .paymentKey(paymentKey)
                    .message("[COMPENSATION CANCEL FAIL] " + e.getMessage())
                    .build());

            // 여기서는 event_log 저장 안함 (Client는 DB 의존 X)
            throw new WebException(
                    ErrorCode.SERVICE_UNAVAILABLE,
                    "보상 트랜잭션 실패",
                    e.getMessage()
            );        }
    }

    public CompletableFuture<String> fallback(String orderId, String amount, Throwable t) {
        loggingBean.error(PaymentLogDto.builder()
                .orderId(orderId)
                .amount(amount)
                .message("[CIRCUIT BREAKER FALLBACK] " + t.getMessage())
                .build());
        return CompletableFuture.failedFuture(
                new WebException(ErrorCode.SERVICE_UNAVAILABLE, "결제 서비스 일시 중단")
        );
    }
}