package org.example.toss_payment.domain.payment.service;

import lombok.RequiredArgsConstructor;
import org.example.toss_payment.core.api.ErrorCode;
import org.example.toss_payment.core.exception.WebException;
import org.example.toss_payment.domain.payment.client.PaymentClient;
import org.example.toss_payment.domain.payment.dto.request.CancelRequest;
import org.example.toss_payment.domain.payment.dto.request.PaymentRequest;
import org.example.toss_payment.domain.payment.dto.response.CancelResponse;
import org.example.toss_payment.domain.payment.dto.response.PaymentDetailResponse;
import org.example.toss_payment.domain.payment.dto.response.PaymentResponse;
import org.example.toss_payment.domain.payment.dto.response.ReceiptResponse;
import org.example.toss_payment.domain.payment.entity.Payment;
import org.example.toss_payment.domain.payment.entity.PaymentCancel;
import org.example.toss_payment.domain.payment.enums.PaymentStatus;
import org.example.toss_payment.domain.payment.event.PaymentCanceledEvent;
import org.example.toss_payment.domain.payment.event.PaymentCompletedEvent;
import org.example.toss_payment.domain.payment.repository.PaymentCancelRepository;
import org.example.toss_payment.domain.payment.repository.PaymentRepository;
import org.example.toss_payment.domain.payment.repository.ReceiptRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentClient paymentClient;
    private final PaymentCancelRepository paymentCancelRepository;
    private final ReceiptRepository receiptRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public PaymentResponse pay(PaymentRequest request) {

        // 1. 비관적 락으로 기존 결제 조회
        Optional<Payment> existing = paymentRepository
                .findByOrderIdForUpdate(request.getOrderId());

        // 2. 멱등성 처리
        if (existing.isPresent()) {
            Payment payment = existing.get();
            if (payment.getStatus() == PaymentStatus.APPROVED) {
                return new PaymentResponse(payment);
            }
            if (payment.getStatus() == PaymentStatus.REQUESTED) {
                throw new WebException(ErrorCode.CONFLICT, "이미 처리 중인 결제입니다.");
            }
        }

        // 3. 결제 생성 (UK 위반 시 동시 요청으로 판단)
        Payment payment = new Payment(request.getOrderId(), request.getAmount());
        try {
            paymentRepository.saveAndFlush(payment);
        } catch (DataIntegrityViolationException e) {
            throw new WebException(ErrorCode.CONFLICT, "이미 처리 중인 결제입니다.");
        }

        // 4. 외부 결제 API 호출 + 보상 트랜잭션
        // 외부 API 성공 후 DB 실패 시 cancelPayment로 보상
        String paymentKey = null;
        try {
            paymentKey = paymentClient.requestPayment(
                    request.getOrderId(), request.getAmount());
            payment.approve(paymentKey);
            paymentRepository.saveAndFlush(payment); // DB 오류 조기 감지
        } catch (Exception e) {
            if (paymentKey != null) {
                // 외부 결제는 승인됐지만 내부 처리 실패 → 보상 트랜잭션
                try {
                    paymentClient.cancelPayment(paymentKey);
                } catch (Exception cancelEx) {
                    // 보상 트랜잭션도 실패 → 수동 처리 필요
                }
            }
            throw e;
        }

        // 5. 커밋 후 영수증/정산 이벤트 발행
        eventPublisher.publishEvent(
                new PaymentCompletedEvent(payment.getId(), payment.getAmount()));

        return new PaymentResponse(payment);
    }

    @Transactional
    public CancelResponse cancel(String orderId, CancelRequest request) {

        // 1. 비관적 락 (동시 부분 취소 방지)
        Payment payment = paymentRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new WebException(ErrorCode.NOT_FOUND, "결제를 찾을 수 없습니다."));

        // 2. 취소 처리 (상태/금액 검증 + remainingAmount 차감)
        payment.cancel(request.getCancelAmount());

        // 3. 외부 API 취소
        paymentClient.cancelPayment(payment.getPaymentKey());

        // 4. 취소 이력 저장
        paymentCancelRepository.save(
                new PaymentCancel(payment.getId(), request.getCancelAmount(), request.getReason()));

        // 5. 커밋 후 영수증/정산 이벤트 발행
        boolean isFullCancel = payment.getStatus() == PaymentStatus.CANCELED;
        eventPublisher.publishEvent(
                new PaymentCanceledEvent(
                        payment.getId(), request.getCancelAmount(),
                        payment.getAmount(), isFullCancel));

        return new CancelResponse(
                orderId, payment.getStatus(), request.getCancelAmount(), payment.getRemainingAmount());
    }

    @Transactional(readOnly = true)
    public PaymentDetailResponse getPayment(String orderId) {

        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new WebException(ErrorCode.NOT_FOUND, "결제를 찾을 수 없습니다."));

        List<PaymentCancel> cancels = paymentCancelRepository.findByPaymentId(payment.getId());

        List<PaymentDetailResponse.CancelHistory> cancelHistories = cancels.stream()
                .map(c -> new PaymentDetailResponse.CancelHistory(c.getCancelAmount(), c.getReason()))
                .toList();

        return new PaymentDetailResponse(
                orderId, payment.getStatus().name(),
                payment.getAmount(), payment.getRemainingAmount(), cancelHistories);
    }

    @Transactional(readOnly = true)
    public List<ReceiptResponse> getReceipts(String orderId) {

        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new WebException(ErrorCode.NOT_FOUND, "결제를 찾을 수 없습니다."));

        return receiptRepository.findByPaymentId(payment.getId()).stream()
                .map(r -> new ReceiptResponse(r.getType().name(), r.getAmount(), r.getStatus().name()))
                .toList();
    }
}
