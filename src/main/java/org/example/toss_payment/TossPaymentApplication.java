package org.example.toss_payment;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableAsync // 🔥 이거 반드시 추가
public class TossPaymentApplication {

    public static void main(String[] args) {
        SpringApplication.run(TossPaymentApplication.class, args);
    }

}
