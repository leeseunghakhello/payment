# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Commands

```bash
./gradlew build              # Compile and build
./gradlew bootRun            # Run application (port 8080)
./gradlew test               # Run all tests
./gradlew test --tests "org.example.toss_payment.PaymentServiceTest"      # Single test class
./gradlew test --tests "org.example.toss_payment.PaymentServiceTest.testMethod"  # Single test method
./gradlew clean build        # Clean rebuild
```

H2 console available at `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:tossdb`).

## Architecture Overview

This is a resilient, event-driven payment processing system built with Spring Boot 3.2, using H2 in-memory DB and Resilience4j for external API stability.

### Layer Structure

```
Controller → Service → PaymentClient (external API)
                ↓
           Repository (JPA)
                ↓
    @TransactionalEventListener (AFTER_COMMIT + @Async)
                ↓
    ReceiptListener / SettlementListener
                ↓
    EventRetryScheduler (every 5s, processes FAIL events)
```

### Key Design Decisions

**1. Concurrency & Idempotency**
- `PaymentRepository.findByOrderIdForUpdate()` uses `@Lock(PESSIMISTIC_WRITE)` — all payment/cancel operations lock on `orderId` first
- If payment status is already `APPROVED`, the existing response is returned (state-based idempotency)
- `Receipt` has a unique constraint on `event_log_id` — duplicate event processing is silently ignored

**2. Event-Driven Post-Processing**
- After payment/cancel commits, `PaymentCompletedEvent` / `PaymentCanceledEvent` are published
- Listeners run async (`@Async`) and only fire after commit (`AFTER_COMMIT`) — decouples receipt/settlement from the core payment transaction
- Async thread pool: 10 core / 50 max / 100 queue capacity

**3. Event Log & Retry**
- Every domain event writes an `EventLog` record (`PENDING → SUCCESS | FAIL`)
- `EventRetryScheduler` polls every 5s for `FAIL` events and retries up to 3 times
- This guarantees eventual consistency even if listeners fail transiently

**4. Compensation Transaction**
- If external payment API succeeds but DB write fails, `PaymentClient.cancelPayment()` is called immediately
- If that compensation call also fails, it's recorded in `event_log` for the scheduler to retry

**5. Resilience4j on External API**
- `PaymentClient` is annotated with `@Retry` (3 attempts, 500ms wait), `@CircuitBreaker` (opens at 50% failure rate), `@TimeLimiter` (3s timeout)
- Timeout does NOT trigger compensation (caller may not be at fault); API failure does

### Payment Status Machine

```
REQUESTED → APPROVED → PARTIALLY_CANCELED → CANCELED
                     ↘ CANCELED
          ↘ FAILED
```

### Entity Summary

| Entity | Key Fields |
|--------|-----------|
| `Payment` | `orderId` (UK), `status`, `remainingAmount`, `paymentKey` |
| `EventLog` | `eventType` (PAYMENT/CANCEL), `status` (PENDING/SUCCESS/FAIL), `retryCount`, `payload` (JSON) |
| `Receipt` | `eventLogId` (UK), `receiptType` (PAYMENT/CANCEL) |
| `Settlement` | linked to Payment; updated on cancel |
| `PaymentCancel` | cancel history per payment |

### Profiles

- Default: port 8080, main application
- `mock`: port 8081, used by `MockPaymentController` to simulate external payment API responses during tests
