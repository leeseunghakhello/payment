package org.example.toss_payment.domain.payment.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.example.toss_payment.domain.payment.enums.EventStatus;
import org.example.toss_payment.domain.payment.enums.EventType;

import java.time.LocalDateTime;

@Entity
@Getter
@NoArgsConstructor
@Table(name = "event_log")
public class EventLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long paymentId;

    @Enumerated(EnumType.STRING)
    private EventType eventType;

    @Enumerated(EnumType.STRING)
    private EventStatus status;

    @Column(columnDefinition = "TEXT")
    private String payload;

    private int retryCount;
    private String errorMessage;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public EventLog(Long paymentId, EventType eventType, String payload) {
        this.paymentId = paymentId;
        this.eventType = eventType;
        this.payload = payload;
        this.status = EventStatus.PENDING;
        this.retryCount = 0;
        this.createdAt = LocalDateTime.now();
    }

    public void success() {
        this.status = EventStatus.SUCCESS;
        this.updatedAt = LocalDateTime.now();
    }

    public void fail(String errorMessage) {
        this.status = EventStatus.FAIL;
        this.retryCount++;
        this.errorMessage = errorMessage;
        this.updatedAt = LocalDateTime.now();
    }

    public boolean canRetry() {
        return this.retryCount < 3;
    }
}