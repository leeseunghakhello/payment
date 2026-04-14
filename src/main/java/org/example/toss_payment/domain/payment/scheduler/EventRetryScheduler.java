package org.example.toss_payment.domain.payment.scheduler;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.example.toss_payment.domain.payment.entity.EventLog;
import org.example.toss_payment.domain.payment.entity.Receipt;
import org.example.toss_payment.domain.payment.entity.Settlement;
import org.example.toss_payment.domain.payment.enums.EventStatus;
import org.example.toss_payment.domain.payment.enums.ReceiptStatus;
import org.example.toss_payment.domain.payment.enums.ReceiptType;
import org.example.toss_payment.domain.payment.repository.EventLogRepository;
import org.example.toss_payment.domain.payment.repository.PaymentCancelRepository;
import org.example.toss_payment.domain.payment.repository.ReceiptRepository;
import org.example.toss_payment.domain.payment.repository.SettlementRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class EventRetryScheduler {

    private static final int MAX_RETRY = 3;

    private final EventLogRepository eventLogRepository;
    private final ReceiptRepository receiptRepository;
    private final SettlementRepository settlementRepository;
    private final PaymentCancelRepository paymentCancelRepository;
    private final ObjectMapper objectMapper;

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void retryFailedEvents() {
        List<EventLog> failedLogs = eventLogRepository
                .findByStatusAndRetryCountLessThan(EventStatus.FAIL, MAX_RETRY);

        for (EventLog log : failedLogs) {
            log.incrementRetry();
            try {
                processEvent(log);
                log.success();
            } catch (Exception e) {
                log.fail();
            }
        }
    }

    private void processEvent(EventLog log) throws Exception {
        Map<String, Object> payload = objectMapper.readValue(
                log.getPayload(), new TypeReference<>() {});

        switch (log.getEventType()) {
            case RECEIPT_PAYMENT -> {
                Long paymentId = toLong(payload.get("paymentId"));
                BigDecimal amount = toBigDecimal(payload.get("amount"));
                receiptRepository.save(
                        new Receipt(paymentId, ReceiptType.PAYMENT, amount, ReceiptStatus.APPROVED));
            }
            case RECEIPT_CANCEL -> {
                Long paymentId = toLong(payload.get("paymentId"));
                BigDecimal cancelAmount = toBigDecimal(payload.get("cancelAmount"));
                boolean fullCancel = (boolean) payload.get("fullCancel");
                ReceiptStatus status = fullCancel ? ReceiptStatus.CANCELED : ReceiptStatus.PARTIALLY_CANCELED;
                receiptRepository.save(
                        new Receipt(paymentId, ReceiptType.CANCEL, cancelAmount, status));
            }
            case SETTLEMENT_PAYMENT -> {
                Long paymentId = toLong(payload.get("paymentId"));
                BigDecimal amount = toBigDecimal(payload.get("amount"));
                settlementRepository.save(new Settlement(paymentId, amount, BigDecimal.ZERO));
            }
            case SETTLEMENT_CANCEL -> {
                Long paymentId = toLong(payload.get("paymentId"));
                BigDecimal totalCancel = paymentCancelRepository.sumCancelAmount(paymentId);
                settlementRepository.findByPaymentId(paymentId)
                        .ifPresent(s -> s.updateCancel(totalCancel));
            }
        }
    }

    private Long toLong(Object value) {
        return ((Number) value).longValue();
    }

    private BigDecimal toBigDecimal(Object value) {
        return new BigDecimal(value.toString());
    }
}
