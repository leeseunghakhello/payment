package org.example.toss_payment.domain.payment.listener;

import lombok.RequiredArgsConstructor;
import org.example.toss_payment.domain.payment.entity.Receipt;
import org.example.toss_payment.domain.payment.enums.ReceiptStatus;
import org.example.toss_payment.domain.payment.enums.ReceiptType;
import org.example.toss_payment.domain.payment.event.PaymentCanceledEvent;
import org.example.toss_payment.domain.payment.event.PaymentCompletedEvent;
import org.example.toss_payment.domain.payment.repository.ReceiptRepository;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class ReceiptListener {

    private final ReceiptRepository receiptRepository;

    @Async
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePaymentCompleted(PaymentCompletedEvent event) {
        receiptRepository.save(
                new Receipt(event.getPaymentId(), ReceiptType.PAYMENT,
                        event.getAmount(), ReceiptStatus.APPROVED));
    }

    @Async
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePaymentCanceled(PaymentCanceledEvent event) {
        ReceiptStatus status = event.isFullCancel()
                ? ReceiptStatus.CANCELED
                : ReceiptStatus.PARTIALLY_CANCELED;

        receiptRepository.save(
                new Receipt(event.getPaymentId(), ReceiptType.CANCEL,
                        event.getCancelAmount(), status));
    }
}
