package org.example.toss_payment.domain.payment.listener;

import lombok.RequiredArgsConstructor;
import org.example.toss_payment.domain.payment.entity.Settlement;
import org.example.toss_payment.domain.payment.event.PaymentCanceledEvent;
import org.example.toss_payment.domain.payment.event.PaymentCompletedEvent;
import org.example.toss_payment.domain.payment.repository.PaymentCancelRepository;
import org.example.toss_payment.domain.payment.repository.SettlementRepository;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;

@Component
@RequiredArgsConstructor
public class SettlementListener {

    private final SettlementRepository settlementRepository;
    private final PaymentCancelRepository paymentCancelRepository;

    @Async
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePaymentCompleted(PaymentCompletedEvent event) {
        settlementRepository.save(
                new Settlement(event.getPaymentId(), event.getAmount(), BigDecimal.ZERO));
    }

    @Async
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePaymentCanceled(PaymentCanceledEvent event) {
        BigDecimal totalCancel = paymentCancelRepository.sumCancelAmount(event.getPaymentId());
        settlementRepository.findByPaymentId(event.getPaymentId())
                .ifPresent(s -> s.updateCancel(totalCancel));
    }
}
