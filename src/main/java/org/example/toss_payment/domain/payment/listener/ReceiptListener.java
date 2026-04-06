package org.example.toss_payment.domain.payment.listener;

import lombok.RequiredArgsConstructor;
import org.example.toss_payment.domain.payment.event.PaymentCanceledEvent;
import org.example.toss_payment.domain.payment.event.PaymentCompletedEvent;
import org.example.toss_payment.core.logging.LoggingBean;
import org.example.toss_payment.core.logging.dto.CancelLogDto;
import org.example.toss_payment.core.logging.dto.PaymentLogDto;
import org.example.toss_payment.domain.payment.entity.EventLog;
import org.example.toss_payment.domain.payment.entity.Receipt;
import org.example.toss_payment.domain.payment.enums.ReceiptStatus;
import org.example.toss_payment.domain.payment.enums.ReceiptType;
import org.example.toss_payment.domain.payment.repository.EventLogRepository;
import org.example.toss_payment.domain.payment.repository.ReceiptRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class ReceiptListener {

    private final ReceiptRepository receiptRepository;
    private final EventLogRepository eventLogRepository;
    private final LoggingBean loggingBean;


    @Async
    @Transactional
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePaymentCompleted(PaymentCompletedEvent event) {

        EventLog logEntity = eventLogRepository.findById(event.getEventLogId())
                .orElseThrow();

        try {
            // 중복 방지
            if (receiptRepository.existsByEventLogId(event.getEventLogId())) {
                logEntity.success();
                return;
            }

            receiptRepository.save(
                    new Receipt(
                            event.getPaymentId(),
                            ReceiptType.PAYMENT,
                            event.getAmount(),
                            ReceiptStatus.APPROVED,
                            event.getEventLogId()
                    )
            );

            logEntity.success();

        } catch (DataIntegrityViolationException e) {
            // 동시 요청으로 인한 중복 → 이미 처리된 것으로 간주
            loggingBean.info(PaymentLogDto.builder()
                    .message("[RECEIPT DUPLICATE] eventLogId=" + event.getEventLogId())
                    .build());
            logEntity.success();
        } catch (Exception e) {
            loggingBean.error(PaymentLogDto.builder()
                    .message("[RECEIPT FAIL] " + e.getMessage())
                    .build());
            logEntity.fail(e.getMessage());
        }
    }


    @Async
    @Transactional
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePaymentCanceled(PaymentCanceledEvent event) {

        EventLog logEntity = eventLogRepository.findById(event.getEventLogId())
                .orElseThrow();

        try {
            // 중복 방지
            if (receiptRepository.existsByEventLogId(event.getEventLogId())) {
                logEntity.success();
                return;
            }

            receiptRepository.save(
                    new Receipt(
                            event.getPaymentId(),
                            ReceiptType.CANCEL,
                            event.getCancelAmount(),
                            event.getReceiptStatus(),
                            event.getEventLogId()
                    )
            );

            logEntity.success();

        } catch (DataIntegrityViolationException e) {
            loggingBean.info(CancelLogDto.builder()
                    .message("[RECEIPT CANCEL DUPLICATE] eventLogId=" + event.getEventLogId())
                    .build());
            logEntity.success();
        } catch (Exception e) {
            loggingBean.error(CancelLogDto.builder()
                    .message("[RECEIPT CANCEL FAIL] " + e.getMessage())
                    .build());
            logEntity.fail(e.getMessage());
        }
    }
}