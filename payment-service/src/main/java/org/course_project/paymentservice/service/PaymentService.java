package org.course_project.paymentservice.service;

import java.time.Instant;
import org.course_project.paymentservice.dto.PaymentCreateRequest;
import org.course_project.paymentservice.dto.PaymentResponse;
import org.course_project.paymentservice.entity.Payment;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.course_project.paymentservice.exception.PaymentNotFoundException;
import org.course_project.paymentservice.mapper.PaymentMapper;
import org.course_project.paymentservice.repository.PaymentRepository;
import org.springframework.stereotype.Service;

@Service
public class PaymentService {

  private final PaymentRepository repository;
  private final PaymentMapper mapper;
  private final PaymentProcessingService processingService;

  public PaymentService(
      PaymentRepository repository,
      PaymentMapper mapper,
      PaymentProcessingService processingService) {
    this.repository = repository;
    this.mapper = mapper;
    this.processingService = processingService;
  }

  public PaymentResponse create(PaymentCreateRequest request, Long userId) {
    Payment payment = mapper.toEntity(request);
    payment.setUserId(userId);
    payment.setStatus(PaymentStatus.PENDING);
    payment.setEventPublishedStatus(null);
    payment.setTimestamp(Instant.now());
    Payment saved = repository.save(payment);
    PaymentResponse acceptedResponse = mapper.toDto(saved);
    processingService.process(saved.getId());
    return acceptedResponse;
  }

  public PaymentResponse get(String id) {
    return mapper.toDto(findPayment(id));
  }

  public Payment findPayment(String id) {
    return repository.findById(id).orElseThrow(() -> new PaymentNotFoundException(id));
  }
}