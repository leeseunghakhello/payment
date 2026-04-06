package org.example.toss_payment.domain.payment.enums;

public enum PaymentStatus {
    READY, // 결제 건이 생성만 된 상태
    REQUESTED,          // 결제 요청이 들어간 상태 → 외부 API 호출 중
    APPROVED,           // 결제 승인 완료
    FAILED,             // 결제 실패
    CANCELING,          // 취소 진행 중 (외부 API 호출 전, 동시 취소 요청 차단용)
    PARTIALLY_CANCELED, // 부분 취소
    CANCELED            // 전체 취소
}