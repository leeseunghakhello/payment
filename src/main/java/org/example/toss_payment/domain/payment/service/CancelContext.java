package org.example.toss_payment.domain.payment.service;

import java.math.BigDecimal;

public record CancelContext(Long paymentId, String orderId, String paymentKey, BigDecimal cancelAmount) {}
