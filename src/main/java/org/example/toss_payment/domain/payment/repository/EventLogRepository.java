package org.example.toss_payment.domain.payment.repository;

import org.example.toss_payment.domain.payment.entity.EventLog;
import org.example.toss_payment.domain.payment.enums.EventStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EventLogRepository extends JpaRepository<EventLog, Long> {

    List<EventLog> findByStatusIn(List<EventStatus> statuses);

    List<EventLog> findByStatus(EventStatus eventStatus);
}