package org.example.toss_payment.domain.payment.batch;

import lombok.RequiredArgsConstructor;
import org.example.toss_payment.core.logging.LoggingBean;
import org.example.toss_payment.core.logging.dto.PaymentLogDto;
import org.example.toss_payment.domain.payment.entity.EventLog;
import org.example.toss_payment.domain.payment.entity.Receipt;
import org.example.toss_payment.domain.payment.entity.Settlement;
import org.example.toss_payment.domain.payment.enums.EventStatus;
import org.example.toss_payment.domain.payment.enums.EventType;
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

@Component
@RequiredArgsConstructor
public class EventRetryScheduler {

    private final EventLogRepository eventLogRepository;
    private final ReceiptRepository receiptRepository;
    private final SettlementRepository settlementRepository;
    private final PaymentCancelRepository paymentCancelRepository;
    private final LoggingBean loggingBean;


    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void retryFailedEvents() {

        List<EventLog> logs = eventLogRepository
                .findByStatus(EventStatus.FAIL);

        for (EventLog logEntity : logs) {

            // retry 제한
            if (!logEntity.canRetry()) {
                loggingBean.info(PaymentLogDto.builder()
                        .message("[RETRY SKIP] id=" + logEntity.getId()
                                + ", type=" + logEntity.getEventType()
                                + ", retryCount=" + logEntity.getRetryCount())
                        .build());
                continue;
            }

            try {
                loggingBean.info(PaymentLogDto.builder()
                        .message("[RETRY START] id=" + logEntity.getId()
                                + ", type=" + logEntity.getEventType())
                        .build());

                if (logEntity.getEventType() == EventType.PAYMENT) {

                    BigDecimal amount = extractAmount(logEntity);

                    if (!receiptRepository.existsByPaymentIdAndType(
                            logEntity.getPaymentId(), ReceiptType.PAYMENT)) {

                        receiptRepository.save(
                                new Receipt(
                                        logEntity.getPaymentId(),
                                        ReceiptType.PAYMENT,
                                        amount,
                                        ReceiptStatus.APPROVED,
                                        logEntity.getId()
                                )
                        );
                    }

                    if (settlementRepository.findByPaymentId(logEntity.getPaymentId()).isEmpty()) {
                        settlementRepository.save(
                                new Settlement(logEntity.getPaymentId(), amount, BigDecimal.ZERO)
                        );
                    }

                } else if (logEntity.getEventType() == EventType.CANCEL) {

                    BigDecimal cancelAmount = extractAmount(logEntity);
                    ReceiptStatus receiptStatus = extractReceiptStatus(logEntity);

                    if (!receiptRepository.existsByPaymentIdAndType(
                            logEntity.getPaymentId(), ReceiptType.CANCEL)) {

                        receiptRepository.save(
                                new Receipt(
                                        logEntity.getPaymentId(),
                                        ReceiptType.CANCEL,
                                        cancelAmount,
                                        receiptStatus,
                                        logEntity.getId()
                                )
                        );
                    }

                    BigDecimal totalCancel = paymentCancelRepository.sumCancelAmount(logEntity.getPaymentId());
                    settlementRepository.findByPaymentId(logEntity.getPaymentId())
                            .ifPresent(settlement -> settlement.updateCancel(totalCancel));
                }

                logEntity.success();

                loggingBean.info(PaymentLogDto.builder()
                        .message("[RETRY SUCCESS] id=" + logEntity.getId()
                                + ", type=" + logEntity.getEventType())
                        .build());

            } catch (Exception e) {

                logEntity.fail(e.getMessage());

                loggingBean.error(PaymentLogDto.builder()
                        .message("[RETRY FAIL] id=" + logEntity.getId()
                                + ", type=" + logEntity.getEventType()
                                + ", retryCount=" + logEntity.getRetryCount()
                                + " - " + e.getMessage())
                        .build());
            }
        }
    }

    private BigDecimal extractAmount(EventLog logEntity) {

        try {
            String payload = logEntity.getPayload();

            if (payload == null) return BigDecimal.ZERO;

            return new BigDecimal(
                    new com.fasterxml.jackson.databind.ObjectMapper()
                            .readTree(payload)
                            .get("amount")
                            .asText()
            );

        } catch (Exception e) {
            loggingBean.error(PaymentLogDto.builder()
                    .message("[PAYLOAD PARSE FAIL] id=" + logEntity.getId()
                            + ", payload=" + logEntity.getPayload()
                            + " - " + e.getMessage())
                    .build());
            return BigDecimal.ZERO;
        }
    }

    private ReceiptStatus extractReceiptStatus(EventLog logEntity) {

        try {
            String payload = logEntity.getPayload();

            if (payload == null) return ReceiptStatus.CANCELED;

            String status = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(payload)
                    .get("receiptStatus")
                    .asText();

            return ReceiptStatus.valueOf(status);

        } catch (Exception e) {
            loggingBean.error(PaymentLogDto.builder()
                    .message("[PAYLOAD PARSE FAIL] id=" + logEntity.getId()
                            + ", payload=" + logEntity.getPayload()
                            + " - " + e.getMessage())
                    .build());
            return ReceiptStatus.CANCELED;
        }
    }
}