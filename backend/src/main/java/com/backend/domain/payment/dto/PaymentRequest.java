package com.backend.domain.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 금액은 받지 않는다. 항상 주문에 저장된 금액으로 결제한다. */
public record PaymentRequest(@NotBlank @Size(max = 100) String cardToken) {
}
