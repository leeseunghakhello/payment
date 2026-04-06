package org.example.toss_payment.domain.payment.service;

import lombok.RequiredArgsConstructor;
import org.example.toss_payment.core.api.ErrorCode;
import org.example.toss_payment.core.exception.WebException;
import org.example.toss_payment.domain.payment.dto.request.CancelRequest;
import org.example.toss_payment.domain.payment.dto.request.PaymentRequest;
import org.example.toss_payment.domain.payment.dto.response.CancelResponse;
import org.example.toss_payment.domain.payment.dto.response.PaymentResponse;
import org.example.toss_payment.domain.payment.entity.Payment;
import org.example.toss_payment.domain.payment.entity.PaymentCancel;
import org.example.toss_payment.domain.payment.enums.PaymentStatus;
import org.example.toss_payment.domain.payment.event.PaymentCanceledEvent;
import org.example.toss_payment.domain.payment.event.PaymentCompletedEvent;
import org.example.toss_payment.domain.payment.repository.PaymentCancelRepository;
import org.example.toss_payment.domain.payment.repository.PaymentRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentTransactionService {

    private final PaymentRepository paymentRepository;
    private final PaymentCancelRepository paymentCancelRepository;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 멱등성 체크 + REQUESTED 상태로 결제 생성.
     * - 이미 APPROVED면 그대로 반환 (호출자가 멱등 처리)
     * - 이미 REQUESTED면 처리 중으로 예외
     */
    @Transactional
    public Payment createPendingPayment(PaymentRequest request) {

        var existing = paymentRepository.findByOrderIdForUpdate(request.getOrderId());

        if (existing.isPresent()) {
            Payment payment = existing.get();
            if (payment.getStatus() == PaymentStatus.APPROVED) {
                return payment;
            }
            if (payment.getStatus() == PaymentStatus.REQUESTED) {
                throw new WebException(ErrorCode.CONFLICT, "이미 처리 중인 결제입니다.");
            }
        }

        Payment payment = new Payment(request.getOrderId(), request.getAmount());
        try {
            paymentRepository.saveAndFlush(payment);
        } catch (DataIntegrityViolationException e) {
            throw new WebException(ErrorCode.CONFLICT, "이미 처리 중인 결제입니다.");
        }
        return payment;
    }

    /**
     * 외부 API 성공 후 APPROVED 확정 + 이벤트 발행.
     */
    @Transactional
    public PaymentResponse approvePayment(Long paymentId, String paymentKey) {
        Payment payment = paymentRepository.findById(paymentId).orElseThrow();
        payment.approve(paymentKey);
        eventPublisher.publishEvent(new PaymentCompletedEvent(payment.getId(), payment.getAmount()));
        return new PaymentResponse(payment);
    }

    /**
     * 결제 FAILED 처리.
     */
    @Transactional
    public void failPayment(Long paymentId) {
        paymentRepository.findById(paymentId).ifPresent(Payment::fail);
    }

    /**
     * 취소 1단계: 비관적 락 + 검증 + CANCELING으로 선차감.
     * 이 트랜잭션이 커밋되면 다른 취소 요청은 CANCELING 상태를 보고 차단됨.
     */
    @Transactional
    public CancelContext prepareCancelPayment(String orderId, CancelRequest request) {
        Payment payment = paymentRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new WebException(ErrorCode.NOT_FOUND, "결제를 찾을 수 없습니다."));

        if (payment.getStatus() == PaymentStatus.CANCELING) {
            throw new WebException(ErrorCode.CONFLICT, "이미 취소 처리 중입니다.");
        }

        payment.startCancel(request.getCancelAmount());
        return new CancelContext(payment.getId(), orderId, payment.getPaymentKey(), request.getCancelAmount());
    }

    /**
     * 취소 2단계: 외부 API 성공 후 최종 상태 확정 + 이력 저장 + 이벤트 발행.
     */
    @Transactional
    public CancelResponse confirmCancelPayment(CancelContext ctx, String reason) {
        Payment payment = paymentRepository.findById(ctx.paymentId()).orElseThrow();
        payment.confirmCancel();

        paymentCancelRepository.save(
                new PaymentCancel(payment.getId(), ctx.cancelAmount(), reason));

        boolean isFullCancel = payment.getStatus() == PaymentStatus.CANCELED;
        eventPublisher.publishEvent(
                new PaymentCanceledEvent(payment.getId(), ctx.cancelAmount(),
                        payment.getAmount(), isFullCancel));

        return new CancelResponse(ctx.orderId(), payment.getStatus(),
                ctx.cancelAmount(), payment.getRemainingAmount());
    }

    /**
     * 취소 롤백: 외부 API 실패 시 CANCELING → 원래 상태로 복원.
     */
    @Transactional
    public void revertCancelPayment(Long paymentId, CancelContext ctx) {
        Payment payment = paymentRepository.findById(paymentId).orElseThrow();
        payment.revertCancel(ctx.cancelAmount());
    }
}
