package org.example.toss_payment.domain.payment.entity;

import jakarta.persistence.*;
import lombok.Getter;
import org.example.toss_payment.domain.payment.enums.ReceiptStatus;
import org.example.toss_payment.domain.payment.enums.ReceiptType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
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
    private ReceiptStatus status;

    private LocalDateTime createdAt;

    protected Receipt() {}

    public Receipt(Long paymentId, ReceiptType type, BigDecimal amount, ReceiptStatus status) {
        this.paymentId = paymentId;
        this.type = type;
        this.amount = amount;
        this.status = status;
        this.createdAt = LocalDateTime.now();
    }
}
