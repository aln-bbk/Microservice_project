package org.course_project.paymentservice.service;

import java.util.List;
import org.course_project.paymentservice.dto.PaymentResponse;
import org.course_project.paymentservice.entity.Payment;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.course_project.paymentservice.mapper.PaymentMapper;
import org.course_project.paymentservice.repository.PaymentRepository;
import org.springframework.stereotype.Service;

@Service
public class PaymentSearchService {

  private final PaymentRepository repository;
  private final PaymentMapper mapper;

  public PaymentSearchService(PaymentRepository repository, PaymentMapper mapper) {
    this.repository = repository;
    this.mapper = mapper;
  }

  public List<PaymentResponse> find(Long userId, Long orderId, PaymentStatus status) {
    List<Payment> found;
    if (userId != null && orderId != null && status != null) {
      found = repository.findByUserIdAndOrderIdAndStatus(userId, orderId, status);
    } else if (userId != null && orderId != null) {
      found = repository.findByUserIdAndOrderId(userId, orderId);
    } else if (userId != null && status != null) {
      found = repository.findByUserIdAndStatus(userId, status);
    } else if (orderId != null && status != null) {
      found = repository.findByOrderIdAndStatus(orderId, status);
    } else if (userId != null) {
      found = repository.findByUserId(userId);
    } else if (orderId != null) {
      found = repository.findByOrderId(orderId);
    } else if (status != null) {
      found = repository.findByStatus(status);
    } else {
      found = repository.findAll();
    }
    return found.stream().map(mapper::toDto).toList();
  }
}