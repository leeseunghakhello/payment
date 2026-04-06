package org.example.toss_payment.domain.payment.listener;

import lombok.RequiredArgsConstructor;
import org.example.toss_payment.domain.payment.event.PaymentCanceledEvent;
import org.example.toss_payment.domain.payment.event.PaymentCompletedEvent;
import org.example.toss_payment.core.logging.LoggingBean;
import org.example.toss_payment.core.logging.dto.CancelLogDto;
import org.example.toss_payment.core.logging.dto.PaymentLogDto;
import org.example.toss_payment.domain.payment.entity.Settlement;
import org.example.toss_payment.domain.payment.repository.PaymentCancelRepository;
import org.example.toss_payment.domain.payment.repository.SettlementRepository;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;

@Component
@RequiredArgsConstructor
public class SettlementListener {

    private final SettlementRepository settlementRepository;
    private final PaymentCancelRepository paymentCancelRepository;
    private final LoggingBean loggingBean;


    @Async
    @Transactional
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePaymentCompleted(PaymentCompletedEvent event) {

        settlementRepository.save(
                new Settlement(
                        event.getPaymentId(),
                        event.getAmount(),
                        BigDecimal.ZERO
                )
        );

        loggingBean.info(PaymentLogDto.builder()
                .message("[SETTLEMENT CREATED] paymentId=" + event.getPaymentId())
                .build());
    }

    @Async
    @Transactional
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePaymentCanceled(PaymentCanceledEvent event) {

        BigDecimal totalCancel = paymentCancelRepository
                .sumCancelAmount(event.getPaymentId());

        settlementRepository.findByPaymentId(event.getPaymentId())
                .ifPresentOrElse(
                        settlement -> settlement.updateCancel(totalCancel),
                        () -> settlementRepository.save(
                                new Settlement(
                                        event.getPaymentId(),
                                        event.getTotalAmount(),
                                        totalCancel
                                )
                        )
                );

        loggingBean.info(CancelLogDto.builder()
                .message("[SETTLEMENT UPDATED] paymentId=" + event.getPaymentId()
                        + ", totalCancel=" + totalCancel)
                .build());
    }
}