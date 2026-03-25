package org.example.toss_payment.domain.payment.entity;

import jakarta.persistence.*;
import lombok.Getter;
import org.example.toss_payment.domain.payment.enums.PaymentStatus;
import org.example.toss_payment.domain.payment.enums.ReceiptType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Table(name = "receipt", uniqueConstraints = {
        @UniqueConstraint(name = "uk_receipt_event_log_id", columnNames = "event_log_id")
})
@Entity
public class Receipt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long paymentId;

    @Enumerated(EnumType.STRING)
    private ReceiptType type;

    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    private PaymentStatus status;

    private Long eventLogId;

    private LocalDateTime createdAt;

    protected Receipt() {}

    public Receipt(Long paymentId, ReceiptType type, BigDecimal amount,
                   PaymentStatus status, Long eventLogId) {
        this.paymentId = paymentId;
        this.type = type;
        this.amount = amount;
        this.status = status;
        this.eventLogId = eventLogId;
        this.createdAt = LocalDateTime.now();
    }
}