package org.example.toss_payment.domain.payment.entity;

import jakarta.persistence.*;
import org.example.toss_payment.domain.payment.enums.EventStatus;
import org.example.toss_payment.domain.payment.enums.EventType;

import java.time.LocalDateTime;

@Entity
public class EventLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EventType eventType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EventStatus status;

    private int retryCount;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String payload;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    protected EventLog() {}

    public EventLog(EventType eventType, String payload) {
        this.eventType = eventType;
        this.status = EventStatus.PENDING;
        this.retryCount = 0;
        this.payload = payload;
        this.createdAt = LocalDateTime.now();
    }

    public void success() {
        this.status = EventStatus.SUCCESS;
        this.updatedAt = LocalDateTime.now();
    }

    public void fail() {
        this.status = EventStatus.FAIL;
        this.updatedAt = LocalDateTime.now();
    }

    public void incrementRetry() {
        this.retryCount++;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public EventType getEventType() { return eventType; }
    public String getPayload() { return payload; }
    public int getRetryCount() { return retryCount; }
}
