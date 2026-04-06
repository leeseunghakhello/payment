package org.example.toss_payment.domain.payment.controller;

import lombok.RequiredArgsConstructor;
import org.example.toss_payment.domain.payment.dto.request.CancelRequest;
import org.example.toss_payment.domain.payment.dto.request.PaymentRequest;
import org.example.toss_payment.domain.payment.dto.response.CancelResponse;
import org.example.toss_payment.domain.payment.dto.response.PaymentDetailResponse;
import org.example.toss_payment.domain.payment.dto.response.PaymentResponse;
import org.example.toss_payment.domain.payment.dto.response.ReceiptResponse;
import org.example.toss_payment.domain.payment.service.PaymentService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/payments")
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping
    public PaymentResponse pay(@RequestBody PaymentRequest request) {
        return paymentService.pay(request);
    }

    @GetMapping("/{orderId}")
    public PaymentDetailResponse get(@PathVariable String orderId) {
        return paymentService.getPayment(orderId);
    }

    @PostMapping("/{orderId}/cancel")
    public CancelResponse cancel(@PathVariable String orderId,
                                 @RequestBody CancelRequest request) {
        return paymentService.cancel(orderId, request);
    }

    @GetMapping("/{orderId}/receipts")
    public List<ReceiptResponse> receipts(@PathVariable String orderId) {
        return paymentService.getReceipts(orderId);
    }
}