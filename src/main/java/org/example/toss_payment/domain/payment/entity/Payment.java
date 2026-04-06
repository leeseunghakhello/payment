package org.example.toss_payment.domain.payment.entity;

import jakarta.persistence.*;
import org.example.toss_payment.core.api.ErrorCode;
import org.example.toss_payment.core.exception.WebException;
import org.example.toss_payment.domain.payment.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "payment", uniqueConstraints = {
        @UniqueConstraint(name = "uk_order_id", columnNames = "order_id")
})
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private String orderId;

    @Column(nullable = false)
    private BigDecimal amount;

    @Column(nullable = false)
    private BigDecimal remainingAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status;

    private String paymentKey;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    protected Payment() {}

    public Payment(String orderId, BigDecimal amount) {
        this.orderId = orderId;
        this.amount = amount;
        this.remainingAmount = amount; // 초기값 = 전체 금액
        this.status = PaymentStatus.REQUESTED;
        this.createdAt = LocalDateTime.now();
    }

    // =========================
    // 결제 요청 상태
    // =========================
    public void request() {
        this.status = PaymentStatus.REQUESTED;
        this.updatedAt = LocalDateTime.now();
    }

    // =========================
    // 결제 승인
    // =========================
    public void approve(String paymentKey) {

        if (this.status != PaymentStatus.REQUESTED) {
            throw new WebException(
                    ErrorCode.CONFLICT,
                    "이미 처리된 결제입니다."
            );        }

        this.paymentKey = paymentKey;
        this.status = PaymentStatus.APPROVED;
        this.updatedAt = LocalDateTime.now();
    }

    // =========================
    // 결제 실패
    // =========================
    public void fail() {
        this.status = PaymentStatus.FAILED;
        this.updatedAt = LocalDateTime.now();
    }

    // =========================
    // 취소 1단계: 검증 + 선차감 + CANCELING
    // 외부 API 호출 전에 호출. 동시 취소 요청 차단.
    // =========================
    public void startCancel(BigDecimal cancelAmount) {

        if (this.status != PaymentStatus.APPROVED
                && this.status != PaymentStatus.PARTIALLY_CANCELED) {
            throw new WebException(
                    ErrorCode.BAD_REQUEST,
                    "취소 불가능 상태입니다."
            );
        }

        if (cancelAmount == null || cancelAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new WebException(
                    ErrorCode.INVALID_INPUT,
                    "취소 금액이 올바르지 않습니다."
            );
        }

        if (this.remainingAmount.compareTo(cancelAmount) < 0) {
            throw new WebException(
                    ErrorCode.BAD_REQUEST,
                    "취소 금액이 남은 금액보다 큽니다."
            );
        }

        this.remainingAmount = this.remainingAmount.subtract(cancelAmount);
        this.status = PaymentStatus.CANCELING;
        this.updatedAt = LocalDateTime.now();
    }

    // =========================
    // 취소 2단계: 외부 API 성공 후 최종 상태 확정
    // =========================
    public void confirmCancel() {
        if (this.remainingAmount.compareTo(BigDecimal.ZERO) == 0) {
            this.status = PaymentStatus.CANCELED;
        } else {
            this.status = PaymentStatus.PARTIALLY_CANCELED;
        }
        this.updatedAt = LocalDateTime.now();
    }

    // =========================
    // 취소 롤백: 외부 API 실패 시 원래 상태로 복원
    // =========================
    public void revertCancel(BigDecimal cancelAmount) {
        this.remainingAmount = this.remainingAmount.add(cancelAmount);
        this.status = this.remainingAmount.compareTo(this.amount) == 0
                ? PaymentStatus.APPROVED
                : PaymentStatus.PARTIALLY_CANCELED;
        this.updatedAt = LocalDateTime.now();
    }

    public String getOrderId() {
        return orderId;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getRemainingAmount() {
        return remainingAmount;
    }

    public Long getId() {
        return id;
    }

    public String getPaymentKey() {
        return paymentKey;
    }
}