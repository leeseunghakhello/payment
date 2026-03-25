package org.example.toss_payment;

import jakarta.transaction.Transactional;
import org.example.toss_payment.domain.payment.client.PaymentClient;
import org.example.toss_payment.domain.payment.dto.request.CancelRequest;
import org.example.toss_payment.domain.payment.dto.request.PaymentRequest;
import org.example.toss_payment.domain.payment.dto.response.PaymentResponse;
import org.example.toss_payment.domain.payment.entity.Payment;
import org.example.toss_payment.domain.payment.enums.PaymentStatus;
import org.example.toss_payment.domain.payment.repository.PaymentRepository;
import org.example.toss_payment.domain.payment.service.PaymentService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
class PaymentServiceTest {

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private PaymentRepository paymentRepository;

    @Test
    @DisplayName("결제 성공 테스트")
    void payment_success() {
        PaymentResponse response = paymentService.pay(
                new PaymentRequest("order-1", new BigDecimal("10000"))
        );

        Payment payment = paymentRepository.findByOrderId(response.getOrderId()).orElseThrow();

        assertThat(payment.getAmount()).isEqualByComparingTo("10000");
        assertThat(payment.getRemainingAmount()).isEqualByComparingTo("10000");
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.APPROVED);
    }

    @Test
    @DisplayName("결제 취소 테스트")
    void cancel_success() {
        paymentService.pay(new PaymentRequest("order-1", new BigDecimal("10000")));

        paymentService.cancel("order-1", new CancelRequest(new BigDecimal("3000"), "단순 변심"));

        Payment payment = paymentRepository.findByOrderId("order-1").orElseThrow();
        assertThat(payment.getRemainingAmount()).isEqualByComparingTo("7000");
    }

    @Test
    @DisplayName("부분 취소 여러 번 테스트")
    void partial_cancel_multiple() {
        paymentService.pay(new PaymentRequest("order-1", new BigDecimal("10000")));

        paymentService.cancel("order-1", new CancelRequest(new BigDecimal("3000"), "부분 취소 1"));
        paymentService.cancel("order-1", new CancelRequest(new BigDecimal("7000"), "부분 취소 2"));

        Payment payment = paymentRepository.findByOrderId("order-1").orElseThrow();
        assertThat(payment.getRemainingAmount()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("잔액 초과 취소 실패")
    void cancel_over_amount_fail() {
        paymentService.pay(new PaymentRequest("order-1", new BigDecimal("10000")));

        assertThatThrownBy(() ->
                paymentService.cancel("order-1", new CancelRequest(new BigDecimal("11000"), "초과 취소"))
        ).isInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName("동시 취소 테스트")
    void concurrent_cancel() throws InterruptedException {
        // @Transactional 없이 실제 트랜잭션 커밋이 일어나야 하므로
        // 데이터 직접 정리
        paymentRepository.findByOrderId("order-1").ifPresent(paymentRepository::delete);

        paymentService.pay(new PaymentRequest("order-1", new BigDecimal("10000")));

        int threadCount = 2;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    paymentService.cancel("order-1", new CancelRequest(new BigDecimal("7000"), "동시 취소"));
                } catch (Exception ignored) {
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();

        Payment payment = paymentRepository.findByOrderId("order-1").orElseThrow();
        assertThat(payment.getRemainingAmount()).isGreaterThanOrEqualTo(BigDecimal.ZERO);
    }
}