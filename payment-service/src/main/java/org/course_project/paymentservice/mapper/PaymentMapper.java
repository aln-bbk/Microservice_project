package org.course_project.paymentservice.mapper;
import org.course_project.paymentservice.dto.PaymentCreateRequest;
import org.course_project.paymentservice.dto.PaymentResponse;
import org.course_project.paymentservice.dto.PaymentUpdateRequest;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.course_project.paymentservice.entity.Payment;


@Mapper(componentModel = "spring")
public interface PaymentMapper {

  @Mapping(target = "id", ignore = true)
  @Mapping(target = "userId", ignore = true)
  @Mapping(target = "status", ignore = true)
  @Mapping(target = "timestamp", ignore = true)
  Payment toEntity(PaymentCreateRequest dto);

  PaymentResponse toDto(Payment entity);
}
