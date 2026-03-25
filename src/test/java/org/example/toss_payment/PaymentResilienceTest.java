package org.example.toss_payment;

import java.util.concurrent.TimeoutException;
import org.example.toss_payment.core.api.ErrorCode;
import org.example.toss_payment.core.exception.WebException;
import org.example.toss_payment.domain.payment.client.PaymentClient;
import org.example.toss_payment.domain.payment.dto.request.PaymentRequest;
import org.example.toss_payment.domain.payment.dto.response.PaymentResponse;
import org.example.toss_payment.domain.payment.entity.Payment;
import org.example.toss_payment.domain.payment.enums.PaymentStatus;
import org.example.toss_payment.domain.payment.repository.EventLogRepository;
import org.example.toss_payment.domain.payment.repository.PaymentRepository;
import org.example.toss_payment.domain.payment.service.PaymentService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.AssertionsForClassTypes.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

@SpringBootTest
class PaymentResilienceTest {

    @Autowired
    PaymentService paymentService;
    @Autowired
    PaymentRepository paymentRepository;
    @MockBean
    EventLogRepository eventLogRepository;


    @MockBean
    PaymentClient paymentClient;

    // =============================================
    // 1. 외부 API 실패 → DB 롤백 (Payment 저장 안 됨 혹은 FAILED 상태)
    // =============================================
    @Test
    @DisplayName("외부 API 실패 시 Payment 상태 FAILED")
    void external_api_fail_payment_status_failed() {
        given(paymentClient.requestPayment(any(), any()))
                .willReturn(CompletableFuture.failedFuture(new RuntimeException("API ERROR")));

        assertThatThrownBy(() ->
                paymentService.pay(new PaymentRequest("order-res-1", new BigDecimal("5000")))
        ).isInstanceOf(WebException.class);

        assertThat(paymentRepository.findByOrderId("order-res-1")).isEmpty();
    }

    // =============================================
    // 2. 외부 API 성공 → 이후 예외 → 보상 트랜잭션(cancelPayment) 호출 확인
    // =============================================
    @Test
    @DisplayName("외부 API 성공 후 DB 저장 실패 시 보상 트랜잭션 호출")
    void compensation_called_when_post_api_exception() {
        String paymentKey = "mock-key-1234";

        given(paymentClient.requestPayment(any(), any()))
                .willReturn(CompletableFuture.completedFuture(paymentKey));

        // API 성공 후 eventLog 저장 시 예외 발생
        given(eventLogRepository.save(any()))
                .willThrow(new RuntimeException("DB save failed"));

        assertThatThrownBy(() ->
                paymentService.pay(new PaymentRequest("order-res-2", new BigDecimal("5000")))
        ).isInstanceOf(WebException.class);

        verify(paymentClient, atLeastOnce()).cancelPayment(paymentKey);
    }

    // =============================================
    // 3. 타임아웃 → 보상 트랜잭션 호출 안 됨, 상태 FAILED
    // =============================================
    @Test
    @DisplayName("타임아웃 발생 시 보상 트랜잭션 호출 안 함")
    void timeout_no_compensation() {
        given(paymentClient.requestPayment(any(), any()))
                .willReturn(CompletableFuture.failedFuture(new TimeoutException("timeout")));

        assertThatThrownBy(() ->
                paymentService.pay(new PaymentRequest("order-res-3", new BigDecimal("5000")))
        ).isInstanceOf(WebException.class);

        verify(paymentClient, never()).cancelPayment(any());

        assertThat(paymentRepository.findByOrderId("order-res-3")).isEmpty();
    }

    // =============================================
    // 5. Circuit Breaker fallback 동작 확인
    // =============================================
    @Test
    @DisplayName("Circuit Breaker fallback 호출 시 SERVICE_UNAVAILABLE")
    void circuit_breaker_fallback() {
        given(paymentClient.requestPayment(any(), any()))
                .willReturn(CompletableFuture.failedFuture(
                        new WebException(ErrorCode.SERVICE_UNAVAILABLE, "결제 서비스 일시 중단")
                ));

        WebException ex = catchThrowableOfType(() ->
                        paymentService.pay(new PaymentRequest("order-res-5", new BigDecimal("5000"))),
                WebException.class
        );

        assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);
    }

    // =============================================
    // 6. 멱등성 - APPROVED 상태 재요청 → 동일 응답 반환
    // =============================================
    @Test
    @DisplayName("이미 APPROVED된 결제 재요청 시 멱등 응답")
    void idempotent_approved_payment() {
        paymentRepository.save(makeApprovedPayment("order-res-6"));

        // API 호출 없이 기존 APPROVED 응답 반환해야 함
        PaymentResponse response = paymentService.pay(
                new PaymentRequest("order-res-6", new BigDecimal("5000"))
        );

        assertThat(response.getOrderId()).isEqualTo("order-res-6");
        verify(paymentClient, never()).requestPayment(any(), any());
    }

    // =============================================
    // 7. 동시 중복 orderId 결제 요청 - 하나만 성공
    // =============================================
    @Test
    @DisplayName("동시 중복 orderId 결제 요청 - 하나만 성공")
    void concurrent_duplicate_order() throws InterruptedException {
        given(paymentClient.requestPayment(any(), any()))
                .willReturn(CompletableFuture.completedFuture("key-concurrent"));

        int threadCount = 5;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);
        AtomicInteger successCount = new AtomicInteger(0);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    paymentService.pay(new PaymentRequest("order-res-7", new BigDecimal("5000")));
                    successCount.incrementAndGet();
                } catch (Exception ignored) {
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();

        assertThat(successCount.get()).isEqualTo(1);
    }

    // =============================================
    // helper
    // =============================================
    private Payment makeApprovedPayment(String orderId) {
        Payment p = new Payment(orderId, new BigDecimal("5000"));
        p.approve("existing-key");
        return p;
    }
}