package org.example.toss_payment.domain.payment.enums;

public enum EventType {
    RECEIPT_PAYMENT,    // 결제 영수증 생성
    RECEIPT_CANCEL,     // 취소 영수증 생성
    SETTLEMENT_PAYMENT, // 결제 정산 생성
    SETTLEMENT_CANCEL   // 취소 정산 갱신
}
