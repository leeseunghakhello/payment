package org.example.toss_payment;

import org.example.toss_payment.domain.payment.entity.Receipt;
import org.example.toss_payment.domain.payment.repository.ReceiptRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
class ReceiptIdempotencyTest {

    @Autowired
    private ReceiptRepository receiptRepository;

    @Test
    void duplicate_event_should_be_blocked() {

        // given
        Long eventLogId = 1L;

        Receipt receipt1 = new Receipt(1L, null, new BigDecimal("1000"), null, eventLogId);
        Receipt receipt2 = new Receipt(1L, null, new BigDecimal("1000"), null, eventLogId);

        // when
        receiptRepository.saveAndFlush(receipt1);

        // then
        assertThatThrownBy(() ->
                receiptRepository.saveAndFlush(receipt2)
        ).isInstanceOf(DataIntegrityViolationException.class);
    }
}