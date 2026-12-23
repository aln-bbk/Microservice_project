package org.course_project.order_service.repository;

import org.course_project.order_service.entity.ProcessedPaymentEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedPaymentEventRepository
    extends JpaRepository<ProcessedPaymentEvent, String> {
}