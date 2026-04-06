package org.example.toss_payment.domain.payment.service;

import org.example.toss_payment.core.api.ErrorCode;
import org.example.toss_payment.domain.payment.event.PaymentCanceledEvent;
import org.example.toss_payment.domain.payment.event.PaymentCompletedEvent;
import org.example.toss_payment.core.exception.WebException;
import org.example.toss_payment.core.logging.LoggingBean;
import org.example.toss_payment.core.logging.dto.CancelLogDto;
import org.example.toss_payment.core.logging.dto.PaymentLogDto;
import org.example.toss_payment.domain.payment.dto.request.CancelRequest;
import org.example.toss_payment.domain.payment.dto.response.CancelResponse;
import org.example.toss_payment.domain.payment.dto.response.ReceiptResponse;
import org.example.toss_payment.domain.payment.entity.*;
import org.example.toss_payment.domain.payment.enums.EventType;
import org.example.toss_payment.domain.payment.enums.ReceiptStatus;
import org.example.toss_payment.domain.payment.repository.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import org.example.toss_payment.domain.payment.client.PaymentClient;
import org.example.toss_payment.domain.payment.dto.response.PaymentDetailResponse;
import org.example.toss_payment.domain.payment.enums.PaymentStatus;
import org.example.toss_payment.domain.payment.dto.request.PaymentRequest;
import org.example.toss_payment.domain.payment.dto.response.PaymentResponse;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentClient paymentClient;

    private final PaymentCancelRepository paymentCancelRepository;
    private final ReceiptRepository receiptRepository;
    private final EventLogRepository eventLogRepository;

    private final ApplicationEventPublisher eventPublisher;

    private final EventLogWriter eventLogWriter;

    private final LoggingBean loggingBean;

    @Transactional
    public PaymentResponse pay(PaymentRequest request) {

        // 1. 기존 결제 조회 (락)
        Optional<Payment> existing = paymentRepository
                .findByOrderIdForUpdate(request.getOrderId());

        if (existing.isPresent()) {
            Payment payment = existing.get();

            // 멱등성 처리
            if (payment.getStatus() == PaymentStatus.APPROVED) {
                return new PaymentResponse(payment);
            }

            if (payment.getStatus() == PaymentStatus.REQUESTED) {
                throw new WebException(
                        ErrorCode.CONFLICT,
                        "이미 처리 중인 결제입니다."
                );
            }
        }



        // 2. 결제 생성
        Payment payment = new Payment(
                request.getOrderId(),
                request.getAmount()
        );

        try {
            paymentRepository.saveAndFlush(payment); // save → saveAndFlush (즉시 UK 충돌 감지)
        } catch (DataIntegrityViolationException e) {
            throw new WebException(
                    ErrorCode.CONFLICT,
                    "이미 처리 중인 결제입니다."
            );
        }

        loggingBean.info(PaymentLogDto.builder()
                .orderId(request.getOrderId())
                .amount(request.getAmount().toString())
                .status("REQUESTED")
                .message("[PAYMENT REQUEST]")
                .build());

        String paymentKey = null;

        try {
            // 3. 외부 결제 요청
            paymentKey = paymentClient
                    .requestPayment(request.getOrderId(), request.getAmount().toString())
                    .join(); // blocking wait

            payment.approve(paymentKey);

            loggingBean.info(PaymentLogDto.builder()
                    .orderId(payment.getOrderId())
                    .paymentKey(paymentKey.substring(0, 4) + "****")
                    .status("APPROVED")
                    .message("[PAYMENT APPROVED]")
                    .build());

            // event log 저장
            EventLog eventLog = new EventLog(
                    payment.getId(),
                    EventType.PAYMENT,
                    String.format("{\"amount\":%s,\"receiptStatus\":\"APPROVED\"}", payment.getAmount())
            );

            eventLogRepository.save(eventLog);

            // 이벤트 발행
            eventPublisher.publishEvent(
                    new PaymentCompletedEvent(
                            payment.getId(),
                            payment.getAmount(),
                            eventLog.getId()
                    )
            );

        } catch (Exception e) {

            // CompletionException 언래핑
            Throwable cause = (e instanceof java.util.concurrent.CompletionException)
                    ? e.getCause() : e;

            // 이미 WebException이면 그대로 rethrow
            if (cause instanceof WebException) {
                payment.fail();
                throw (WebException) cause;
            }

            loggingBean.error(PaymentLogDto.builder()
                    .orderId(request.getOrderId())
                    .status("FAILED")
                    .message("[PAYMENT FAIL] " + cause.getClass().getSimpleName())
                    .build());

            // 타임아웃: 외부 API가 아직 처리 중일 수 있으므로 보상 트랜잭션 X
            if (cause instanceof java.util.concurrent.TimeoutException) {
                payment.fail();
                throw new WebException(
                        ErrorCode.SERVICE_UNAVAILABLE,
                        "결제 요청 타임아웃. 잠시 후 결제 상태를 확인해주세요."
                );
            }

            // 그 외: 외부 API 성공했는데 이후 실패한 경우 보상 트랜잭션
            if (paymentKey != null) {
                try {
                    paymentClient.cancelPayment(paymentKey);
                } catch (Exception cancelEx) {
                    loggingBean.error(PaymentLogDto.builder()
                            .orderId(request.getOrderId())
                            .message("[COMPENSATION FAIL] " + cancelEx.getMessage())
                            .build());
                    eventLogWriter.saveFailLog(payment.getId(), cancelEx.getMessage());
                }
            }

            payment.fail();
            throw new WebException(
                    ErrorCode.INTERNAL_SERVER_ERROR,
                    "결제 처리 중 오류 발생",
                    cause.getMessage()
            );
        }

        return new PaymentResponse(payment);
    }

    @Transactional
    public CancelResponse cancel(String orderId, CancelRequest request) {

        loggingBean.info(CancelLogDto.builder()
                .orderId(orderId)
                .cancelAmount(request.getCancelAmount().toString())
                .message("[CANCEL REQUEST]")
                .build());

        Payment payment = paymentRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() ->
                        new WebException(
                                ErrorCode.NOT_FOUND,
                                "결제 정보를 찾을 수 없습니다."
                        )
                );

        // 1. 취소 처리 (상태/금액 검증 포함)
        payment.cancel(request.getCancelAmount());

        // 2. 외부 API 취소 요청 (실패 시 예외 발생 → 트랜잭션 롤백)
        paymentClient.cancelPayment(payment.getPaymentKey());

        // 3. 취소 이력 저장
        paymentCancelRepository.save(
                new PaymentCancel(
                        payment.getId(),
                        request.getCancelAmount(),
                        request.getReason()
                )
        );

        // 4. receipt status 결정 (전액 취소 vs 부분 취소)
        ReceiptStatus receiptStatus = payment.getStatus() == PaymentStatus.CANCELED
                ? ReceiptStatus.CANCELED
                : ReceiptStatus.PARTIALLY_CANCELED;

        // 5. event log 저장
        EventLog eventLog = new EventLog(
                payment.getId(),
                EventType.CANCEL,
                String.format("{\"amount\":%s,\"receiptStatus\":\"%s\"}",
                        request.getCancelAmount(), receiptStatus.name())
        );
        eventLogRepository.save(eventLog);

        // 6. 이벤트 발행
        eventPublisher.publishEvent(
                new PaymentCanceledEvent(
                        payment.getId(),
                        request.getCancelAmount(),
                        payment.getAmount(),
                        eventLog.getId(),
                        receiptStatus
                )
        );

        loggingBean.info(CancelLogDto.builder()
                .orderId(orderId)
                .cancelAmount(request.getCancelAmount().toString())
                .remainingAmount(payment.getRemainingAmount().toString())
                .message("[CANCEL SUCCESS]")
                .build());

        return new CancelResponse(
                orderId,
                payment.getStatus(),
                request.getCancelAmount(),
                payment.getRemainingAmount()
        );
    }

    @Transactional(readOnly = true)
    public PaymentDetailResponse getPayment(String orderId) {

        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() ->
                        new WebException(
                                ErrorCode.NOT_FOUND,
                                "결제 정보를 찾을 수 없습니다."
                        )
                );
        List<PaymentCancel> cancels = paymentCancelRepository.findByPaymentId(payment.getId());

        List<PaymentDetailResponse.CancelHistory> cancelHistories =
                cancels.stream()
                        .map(c -> new PaymentDetailResponse.CancelHistory(
                                c.getCancelAmount(),
                                c.getReason()
                        ))
                        .toList();

        return new PaymentDetailResponse(
                orderId,
                payment.getStatus().name(),
                payment.getAmount(),
                payment.getRemainingAmount(),
                cancelHistories
        );
    }

    @Transactional(readOnly = true)
    public List<ReceiptResponse> getReceipts(String orderId) {

        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() ->
                        new WebException(
                                ErrorCode.NOT_FOUND,
                                "결제 정보를 찾을 수 없습니다."
                        )
                );
        return receiptRepository.findByPaymentId(payment.getId())
                .stream()
                .map(r -> new ReceiptResponse(
                        r.getType().name(),
                        r.getAmount(),
                        r.getStatus().name()
                ))
                .toList();
    }
}