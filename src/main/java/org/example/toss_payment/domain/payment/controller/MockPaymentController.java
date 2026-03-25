package org.example.toss_payment.domain.payment.controller;

import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/mock")
public class MockPaymentController {

    @PostMapping("/pay")
    public Map<String, String> pay(@RequestBody Map<String, String> request) {

        return Map.of(
                "paymentKey", UUID.randomUUID().toString()
        );
    }

    @PostMapping("/cancel")
    public void cancel(@RequestBody Map<String, String> request) {
        // 아무것도 안함 (mock)
    }
}