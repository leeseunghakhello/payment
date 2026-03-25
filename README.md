# Toss Payment System

토스페이먼츠 결제 플로우를 참고하여 구현한 결제 시스템입니다.
데이터 정합성과 장애 대응을 핵심 목표로 설계했습니다.

## Tech Stack

- **Java 17 / Spring Boot 3.2**
- **Spring Data JPA / H2 (in-memory)**
- **Resilience4j** — Retry, CircuitBreaker, TimeLimiter
- **Spring WebFlux WebClient** — 비동기 외부 API 호출
- **Spring Events** — 비동기 이벤트 기반 후처리

## Architecture

```
Controller → Service → PaymentClient (외부 결제 API)
                ↓
           Repository (JPA)
                ↓
    @TransactionalEventListener (AFTER_COMMIT + @Async)
                ↓
    ReceiptListener / SettlementListener
                ↓
    EventRetryScheduler (5초마다 FAIL 이벤트 재처리)
```

## Key Design

### 1. 동시성 & 멱등성
- `orderId` 기준 `SELECT FOR UPDATE` (비관적 락)으로 중복 요청 방어
- 이미 `APPROVED` 상태인 경우 기존 응답 반환 (상태 기반 멱등성)
- `Receipt`는 `event_log_id`에 유니크 제약 → 중복 이벤트 처리 무시

### 2. 이벤트 기반 후처리
- 결제/취소 커밋 후 `PaymentCompletedEvent` / `PaymentCanceledEvent` 발행
- `AFTER_COMMIT + @Async`로 영수증·정산 처리를 결제 트랜잭션과 분리
- 비동기 스레드풀: core 10 / max 50 / queue 100

### 3. 이벤트 로그 & 재처리
- 모든 도메인 이벤트는 `EventLog` 테이블에 기록 (`PENDING → SUCCESS | FAIL`)
- `EventRetryScheduler`가 5초마다 `FAIL` 이벤트 폴링, 최대 3회 재시도
- 일시적 장애에서도 최종 일관성(Eventual Consistency) 보장

### 4. 보상 트랜잭션
- 외부 API 성공 후 DB 저장 실패 시 → 즉시 결제 취소(보상 트랜잭션) 수행
- 보상 호출도 실패하면 `event_log`에 기록 → 스케줄러가 재처리

### 5. Resilience4j
- `@Retry`: 3회 재시도, 500ms 간격
- `@CircuitBreaker`: 실패율 50% 초과 시 차단
- `@TimeLimiter`: 3초 타임아웃 (타임아웃은 보상 트랜잭션 미발생)

## Payment Status

```
REQUESTED → APPROVED → PARTIALLY_CANCELED → CANCELED
                     ↘ CANCELED
          ↘ FAILED
```

## Entity

| Entity | 주요 필드 |
|--------|----------|
| `Payment` | `orderId` (UK), `status`, `remainingAmount`, `paymentKey` |
| `EventLog` | `eventType`, `status` (PENDING/SUCCESS/FAIL), `retryCount`, `payload` |
| `Receipt` | `eventLogId` (UK), `receiptType` |
| `Settlement` | Payment와 연결, 취소 시 업데이트 |
| `PaymentCancel` | 취소 이력 |

## Getting Started

```bash
# 빌드
./gradlew build

# 실행 (port 8080)
./gradlew bootRun

# 테스트
./gradlew test

# Mock 서버 실행 (port 8081)
./gradlew bootRun --args='--spring.profiles.active=mock'
```

H2 Console: `http://localhost:8080/h2-console`
JDBC URL: `jdbc:h2:mem:tossdb`

## API

| Method | Endpoint | 설명 |
|--------|----------|------|
| POST | `/payments` | 결제 요청 |
| GET | `/payments/{orderId}` | 결제 조회 |
| POST | `/payments/{orderId}/cancel` | 결제 취소 |
| GET | `/payments/{orderId}/receipts` | 영수증 조회 |
