package org.example.toss_payment.domain.payment.enums;

public enum PaymentStatus {
    READY, // 결제 건이 생성만 된 상태
    REQUESTED, // 결제 요처잉 들어간 상태 -> PG사나 외부 결제 시스템에 결제를 시도 중인 단계
    APPROVED, // 결제 승인 완료
    FAILED, // 결제 실패
    PARTIALLY_CANCELED, // 부분 취소
    CANCELED // 전체 취소
}