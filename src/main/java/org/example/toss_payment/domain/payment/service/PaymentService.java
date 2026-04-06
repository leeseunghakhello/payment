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
import org.example.toss_payment.domain.payment.repository.PaymentCancelRepository;
import org.example.toss_payment.domain.payment.repository.PaymentRepository;
import org.example.toss_payment.domain.payment.repository.ReceiptRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentTransactionService paymentTxService;
    private final PaymentClient paymentClient;
    private final PaymentRepository paymentRepository;
    private final PaymentCancelRepository paymentCancelRepository;
    private final ReceiptRepository receiptRepository;

    // @Transactional 없음 — 트랜잭션은 paymentTxService 내부에서 각각 관리
    public PaymentResponse pay(PaymentRequest request) {

        // 1. 멱등성 체크 + REQUESTED 저장 (단기 트랜잭션)
        Payment payment = paymentTxService.createPendingPayment(request);

        if (payment.getStatus() == PaymentStatus.APPROVED) {
            return new PaymentResponse(payment); // 멱등: 이미 승인된 결제
        }

        // 2. 외부 결제 API 호출 (트랜잭션 밖 — DB 커넥션 미점유)
        String paymentKey;
        try {
            paymentKey = paymentClient.requestPayment(request.getOrderId(), request.getAmount());
        } catch (Exception e) {
            paymentTxService.failPayment(payment.getId());
            throw new WebException(ErrorCode.INTERNAL_SERVER_ERROR, "결제 처리 중 오류가 발생했습니다.");
        }

        // 3. APPROVED 확정 + 이벤트 발행 (새 트랜잭션)
        try {
            return paymentTxService.approvePayment(payment.getId(), paymentKey);
        } catch (Exception e) {
            // 보상 트랜잭션: 외부 API는 성공했는데 DB 저장 실패
            paymentClient.cancelPayment(paymentKey);
            paymentTxService.failPayment(payment.getId());
            throw new WebException(ErrorCode.INTERNAL_SERVER_ERROR, "결제 처리 중 오류가 발생했습니다.");
        }
    }

    // @Transactional 없음 — 트랜잭션은 paymentTxService 내부에서 각각 관리
    public CancelResponse cancel(String orderId, CancelRequest request) {

        // 1. 비관적 락 + 검증 + CANCELING으로 선차감 (단기 트랜잭션)
        CancelContext ctx = paymentTxService.prepareCancelPayment(orderId, request);

        // 2. 외부 취소 API 호출 (트랜잭션 밖 — DB 커넥션 미점유)
        try {
            paymentClient.cancelPayment(ctx.paymentKey());
        } catch (Exception e) {
            // 보상: CANCELING → 원래 상태로 복원
            paymentTxService.revertCancelPayment(ctx.paymentId(), ctx);
            throw new WebException(ErrorCode.INTERNAL_SERVER_ERROR, "취소 처리 중 오류가 발생했습니다.");
        }

        // 3. 최종 상태 확정 + 이력 저장 + 이벤트 발행 (새 트랜잭션)
        return paymentTxService.confirmCancelPayment(ctx, request.getReason());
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
