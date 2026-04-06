# Payment System

데이터 정합성과 장애 대응을 핵심 목표로 설계한 결제 시스템입니다.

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

결제 핵심 로직과 부가 처리(영수증, 정산)를 분리하기 위해 Spring Events를 사용합니다.

**왜 직접 호출하지 않나?**

직접 호출 방식에서는 영수증 저장 실패가 결제 트랜잭션 롤백으로 이어집니다.
결제는 외부 API에서 이미 성공했는데 부가 처리 실패로 고객에게 결제 실패를 응답하는 문제가 생깁니다.

**흐름**

```
pay() 트랜잭션
 └─ 외부 API 호출
 └─ payment 저장
 └─ eventLog 저장
 └─ publishEvent()  ← "결제 완료" 신호만 던지고 끝
     ↓ (트랜잭션 커밋 → 클라이언트에 응답 반환)
     ↓ AFTER_COMMIT, 별도 스레드(@Async)
 ├─ ReceiptListener    → 영수증 생성
 └─ SettlementListener → 정산 생성
      ↓ (실패 시)
 EventRetryScheduler   → 5초마다 재시도
```

**핵심 어노테이션**

```java
@Async                          // 별도 스레드에서 실행 (PaymentService는 기다리지 않음)
@Transactional                  // 리스너 전용 새 트랜잭션 시작
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
// 결제 트랜잭션이 완전히 커밋된 후에만 실행
// → 커밋 전에 실행하면 결제 롤백 시 영수증만 남는 데이터 불일치 발생
```

`PaymentCompletedEvent`를 두 리스너(`ReceiptListener`, `SettlementListener`)가 동시에 구독하며, `PaymentService`는 이후 동작을 전혀 알지 못합니다.

- 비동기 스레드풀: core 10 / max 50 / queue 100

### 3. 이벤트 로그 & 재처리
- 모든 도메인 이벤트는 `EventLog` 테이블에 기록 (`PENDING → SUCCESS | FAIL`)
- `EventRetryScheduler`가 5초마다 `FAIL` 이벤트 폴링, 최대 3회 재시도
- 일시적 장애에서도 최종 일관성(Eventual Consistency) 보장

### 4. 보상 트랜잭션

외부 API는 성공했지만 이후 내 서버에서 실패한 경우, 외부 API에 취소를 요청해 데이터 정합성을 맞춥니다.

```
외부 API 결제 성공 (paymentKey 발급)
    ↓
DB 저장 실패 (네트워크 순단, DB 락 타임아웃 등)
    ↓
보상 트랜잭션: 외부 API에 취소 요청
    ↓ (성공)              ↓ (실패)
데이터 정합성 유지    event_log에 FAIL 기록
                          ↓
                    EventRetryScheduler가 5초마다 재시도
```

**타임아웃은 보상 트랜잭션을 실행하지 않습니다.**

타임아웃 시점에 외부 API가 이미 결제를 완료했을 수도 있습니다.
이 상태에서 보상 취소를 보내면 실제로는 결제+취소가 모두 발생하는데, 고객은 결제가 안 됐다고 인지하는 불일치가 생깁니다.
그래서 타임아웃은 `FAILED` 처리 후 고객에게 "잠시 후 상태 확인" 안내만 합니다.

### 5. Resilience4j

외부 결제 API 호출(`PaymentClient`)에 3가지 보호 장치를 적용합니다.

**Retry (재시도)**

일시적 실패 시 자동으로 다시 시도합니다.

```
1차 시도 → 실패
  500ms 대기
2차 시도 → 실패
  500ms 대기
3차 시도 → 실패 → 최종 실패로 처리 (CircuitBreaker에 실패 1건 집계)
```

**CircuitBreaker (서킷 브레이커)**

외부 API가 지속적으로 실패하면 요청 자체를 차단해 서버를 보호합니다.

```
[CLOSED - 정상]
 요청 → 외부 API 호출
 실패율 50% 초과 → OPEN 전환

[OPEN - 차단]
 요청 → 외부 API 호출 없이 즉시 fallback 실행
 일정 시간 후 → HALF_OPEN 전환

[HALF_OPEN - 탐색]
 일부 요청만 실제 호출
 성공 → CLOSED 복구 / 실패 → OPEN 유지
```

OPEN 상태에서는 스레드가 타임아웃을 기다리지 않고 즉시 `"결제 서비스 일시 중단"` 에러를 반환해, 외부 API 장애가 내 서버 전체로 전파되는 것을 막습니다.

**TimeLimiter (타임아웃)**

외부 API가 응답을 주지 않을 때 3초 후 강제로 연결을 끊습니다.
타임아웃 예외는 보상 트랜잭션 없이 `FAILED` 처리합니다. (위 보상 트랜잭션 참고)

**세 장치의 실행 순서**

```
요청
 ↓
[TimeLimiter] 3초 제한 설정
 ↓
[CircuitBreaker] OPEN이면 즉시 fallback, 아니면 통과
 ↓
[Retry] 실패 시 최대 3회 재시도
 ↓
외부 API 호출
```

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
