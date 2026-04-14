package org.example.toss_payment.domain.payment.listener;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.example.toss_payment.domain.payment.entity.EventLog;
import org.example.toss_payment.domain.payment.entity.Settlement;
import org.example.toss_payment.domain.payment.enums.EventType;
import org.example.toss_payment.domain.payment.event.PaymentCanceledEvent;
import org.example.toss_payment.domain.payment.event.PaymentCompletedEvent;
import org.example.toss_payment.domain.payment.repository.EventLogRepository;
import org.example.toss_payment.domain.payment.repository.PaymentCancelRepository;
import org.example.toss_payment.domain.payment.repository.SettlementRepository;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class SettlementListener {

    private final SettlementRepository settlementRepository;
    private final PaymentCancelRepository paymentCancelRepository;
    private final EventLogRepository eventLogRepository;
    private final ObjectMapper objectMapper;

    @Async
    @Transactional
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePaymentCompleted(PaymentCompletedEvent event) {
        EventLog log = eventLogRepository.save(new EventLog(
                EventType.SETTLEMENT_PAYMENT,
                toJson(Map.of("paymentId", event.getPaymentId(), "amount", event.getAmount().toPlainString()))
        ));
        try {
            settlementRepository.save(
                    new Settlement(event.getPaymentId(), event.getAmount(), BigDecimal.ZERO));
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
                EventType.SETTLEMENT_CANCEL,
                toJson(Map.of("paymentId", event.getPaymentId()))
        ));
        try {
            BigDecimal totalCancel = paymentCancelRepository.sumCancelAmount(event.getPaymentId());
            settlementRepository.findByPaymentId(event.getPaymentId())
                    .ifPresent(s -> s.updateCancel(totalCancel));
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
