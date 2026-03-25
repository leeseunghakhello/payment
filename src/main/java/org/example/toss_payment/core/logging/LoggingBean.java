package org.example.toss_payment.core.logging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.toss_payment.core.logging.dto.CancelLogDto;
import org.example.toss_payment.core.logging.dto.PaymentLogDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class LoggingBean {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final Map<Class<?>, Logger> LOGGER_MAP = Map.of(
            PaymentLogDto.class, LoggerFactory.getLogger("com.toss.payment_log"),
            CancelLogDto.class,  LoggerFactory.getLogger("com.toss.cancel_log")
    );

    private static final Logger customLog = LoggerFactory.getLogger("com.toss.custom_log");

    public void info(Object logDto) {
        write(logDto, false);
    }

    public void error(Object logDto) {
        write(logDto, true);
    }

    private void write(Object logDto, boolean isError) {
        if (logDto == null) {
            customLog.warn("로그 데이터가 null입니다.");
            return;
        }
        try {
            Logger logger = LOGGER_MAP.getOrDefault(logDto.getClass(), customLog);
            String json = objectMapper.writeValueAsString(logDto);
            if (isError) logger.error(json);
            else logger.info(json);
        } catch (Exception e) {
            customLog.error("로그 기록 중 오류: {}", e.getMessage(), e);
        }
    }
}