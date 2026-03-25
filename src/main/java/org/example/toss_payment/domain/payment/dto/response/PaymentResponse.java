package org.example.toss_payment.domain.payment.dto.response;


import org.example.toss_payment.domain.payment.entity.Payment;

public class PaymentResponse {

    private String orderId;
    private String status;

    public PaymentResponse(Payment payment) {
        this.orderId = payment.getOrderId();
        this.status = payment.getStatus().name();
    }

    public String getOrderId() {
        return orderId;
    }

    public String getStatus() {
        return status;
    }
}
