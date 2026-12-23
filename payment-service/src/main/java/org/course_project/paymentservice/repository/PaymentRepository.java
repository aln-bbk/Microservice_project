package org.course_project.paymentservice.repository;

import java.util.Collection;
import java.util.List;
import org.course_project.paymentservice.entity.Payment;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PaymentRepository extends MongoRepository<Payment, String> {

  List<Payment> findByUserId(Long userId);

  List<Payment> findByOrderId(Long orderId);

  List<Payment> findByStatus(PaymentStatus status);

  List<Payment> findByUserIdAndOrderId(Long userId, Long orderId);

  List<Payment> findByUserIdAndStatus(Long userId, PaymentStatus status);

  List<Payment> findByOrderIdAndStatus(Long orderId, PaymentStatus status);

  List<Payment> findByUserIdAndOrderIdAndStatus(Long userId, Long orderId,
                                                PaymentStatus status);

  List<Payment> findByEventPublishedFalseAndStatusIn(
      Collection<PaymentStatus> statuses
  );
}
