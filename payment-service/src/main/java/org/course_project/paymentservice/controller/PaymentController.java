package org.course_project.paymentservice.controller;

import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.course_project.paymentservice.dto.PaymentCreateRequest;
import org.course_project.paymentservice.dto.PaymentResponse;
import org.course_project.paymentservice.entity.PaymentStatus;
import org.course_project.paymentservice.integration.OrderOwnershipClient;
import org.course_project.paymentservice.service.PaymentCalculationService;
import org.course_project.paymentservice.service.PaymentSearchService;
import org.course_project.paymentservice.service.PaymentService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

  private final PaymentService paymentService;
  private final PaymentSearchService searchService;
  private final PaymentCalculationService calculationService;
  private final OrderOwnershipClient orderOwnershipClient;

  public PaymentController(
      PaymentService paymentService,
      PaymentSearchService searchService,
      PaymentCalculationService calculationService,
      OrderOwnershipClient orderOwnershipClient) {
    this.paymentService = paymentService;
    this.searchService = searchService;
    this.calculationService = calculationService;
    this.orderOwnershipClient = orderOwnershipClient;
  }

  @PostMapping
  @PreAuthorize("hasAnyRole('USER','ADMIN')")
  public ResponseEntity<PaymentResponse> create(
      @Valid @RequestBody PaymentCreateRequest request,
      @AuthenticationPrincipal Jwt jwt) {
    Long userId = currentUserId(jwt);
    if (!isAdmin(jwt)) {
      orderOwnershipClient.verifyOwner(request.orderId(), userId, jwt.getTokenValue());
    }
    return ResponseEntity.status(HttpStatus.ACCEPTED)
        .body(paymentService.create(request, userId));
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('USER','ADMIN')")
  public List<PaymentResponse> find(
      @RequestParam(required = false) Long userId,
      @RequestParam(required = false) Long orderId,
      @RequestParam(required = false) PaymentStatus status,
      @AuthenticationPrincipal Jwt jwt) {
    Long effectiveUserId = isAdmin(jwt) ? userId : currentUserId(jwt);
    return searchService.find(effectiveUserId, orderId, status);
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasAnyRole('USER','ADMIN')")
  public PaymentResponse getById(
      @PathVariable String id,
      @AuthenticationPrincipal Jwt jwt) {
    PaymentResponse payment = paymentService.get(id);
    if (!isAdmin(jwt) && !payment.userId().equals(currentUserId(jwt))) {
      throw new AccessDeniedException("You can access only your own payments");
    }
    return payment;
  }

  @GetMapping("/users/{user_id}/summary")
  @PreAuthorize("hasAnyRole('USER','ADMIN')")
  public BigDecimal userSummary(
      @PathVariable("user_id") Long requestedUserId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
      @AuthenticationPrincipal Jwt jwt) {
    Long effectiveUserId = isAdmin(jwt) ? requestedUserId : currentUserId(jwt);
    if (!isAdmin(jwt) && !requestedUserId.equals(effectiveUserId)) {
      throw new AccessDeniedException("You can view only your own summary");
    }
    return calculationService.userTotal(effectiveUserId, from, to);
  }

  @GetMapping("/summary")
  @PreAuthorize("hasRole('ADMIN')")
  public BigDecimal allSummary(
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
    return calculationService.allTotal(from, to);
  }

  private boolean isAdmin(Jwt jwt) {
    return "ADMIN".equals(jwt.getClaimAsString("role"));
  }

  private Long currentUserId(Jwt jwt) {
    Object value = jwt.getClaim("userId");
    if (value == null) {
      throw new AccessDeniedException("userId claim is missing in JWT");
    }
    try {
      return Long.valueOf(value.toString());
    } catch (NumberFormatException e) {
      throw new AccessDeniedException("Invalid userId claim in JWT");
    }
  }
}