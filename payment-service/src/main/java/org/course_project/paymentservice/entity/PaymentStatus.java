package org.course_project.paymentservice.entity;

public enum PaymentStatus {
  PENDING,
  SUCCESS,
  FAILED;

  public static PaymentStatus fromRandomNumber(int number) {

    return Math.floorMod(number, 2) == 0
        ? SUCCESS
        : FAILED;
  }
}