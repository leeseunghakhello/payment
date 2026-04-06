package org.example.toss_payment.domain.payment.service;

import lombok.RequiredArgsConstructor;
import org.example.toss_payment.domain.payment.entity.EventLog;
import org.example.toss_payment.domain.payment.enums.EventType;
import org.example.toss_payment.domain.payment.repository.EventLogRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class EventLogWriter {

    private final EventLogRepository eventLogRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveFailLog(Long paymentId, String errorMessage) {
        EventLog failLog = new EventLog(
                paymentId,
                EventType.CANCEL,
                "{\"amount\":0,\"reason\":\"COMPENSATION_FAILED\"}"
        );
        failLog.fail(errorMessage);
        eventLogRepository.save(failLog);
    }
}