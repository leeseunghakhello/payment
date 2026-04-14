package org.example.toss_payment.domain.payment.listener;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.example.toss_payment.domain.payment.entity.EventLog;
import org.example.toss_payment.domain.payment.entity.Receipt;
import org.example.toss_payment.domain.payment.enums.EventStatus;
import org.example.toss_payment.domain.payment.enums.EventType;
import org.example.toss_payment.domain.payment.enums.ReceiptStatus;
import org.example.toss_payment.domain.payment.enums.ReceiptType;
import org.example.toss_payment.domain.payment.event.PaymentCanceledEvent;
import org.example.toss_payment.domain.payment.event.PaymentCompletedEvent;
import org.example.toss_payment.domain.payment.repository.EventLogRepository;
import org.example.toss_payment.domain.payment.repository.ReceiptRepository;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class ReceiptListener {

    private final ReceiptRepository receiptRepository;
    private final EventLogRepository eventLogRepository;
    private final ObjectMapper objectMapper;

    @Async
    @Transactional
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePaymentCompleted(PaymentCompletedEvent event) {
        EventLog log = eventLogRepository.save(new EventLog(
                EventType.RECEIPT_PAYMENT,
                toJson(Map.of("paymentId", event.getPaymentId(), "amount", event.getAmount().toPlainString()))
        ));
        try {
            receiptRepository.save(
                    new Receipt(event.getPaymentId(), ReceiptType.PAYMENT,
                            event.getAmount(), ReceiptStatus.APPROVED));
            log.success();
        } catch (Exception e) {
            log.fail();
        }
    }

    @Async
    @Transactional
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePaymentCanceled(PaymentCanceledEvent event) {
        EventLog log = eventLogRepository.save(new EventLog(
                EventType.RECEIPT_CANCEL,
                toJson(Map.of(
                        "paymentId", event.getPaymentId(),
                        "cancelAmount", event.getCancelAmount().toPlainString(),
                        "fullCancel", event.isFullCancel()
                ))
        ));
        try {
            ReceiptStatus status = event.isFullCancel()
                    ? ReceiptStatus.CANCELED
                    : ReceiptStatus.PARTIALLY_CANCELED;
            receiptRepository.save(
                    new Receipt(event.getPaymentId(), ReceiptType.CANCEL,
                            event.getCancelAmount(), status));
            log.success();
        } catch (Exception e) {
            log.fail();
        }
    }

    private String toJson(Map<String, Object> data) {
        try {
            return objectMapper.writeValueAsString(data);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("이벤트 직렬화 실패", e);
        }
    }
}
