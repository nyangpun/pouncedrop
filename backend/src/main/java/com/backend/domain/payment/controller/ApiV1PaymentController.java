package com.backend.domain.payment.controller;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.backend.domain.payment.dto.PaymentRequest;
import com.backend.domain.payment.dto.PaymentResponse;
import com.backend.domain.payment.dto.RefundResponse;
import com.backend.domain.payment.service.PaymentService;
import com.backend.global.response.ApiResponse;
import com.backend.global.security.LoginUser;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@Tag(name = "결제와 환불")
@RestController
@RequestMapping("/api/v1/orders/{orderId}")
@RequiredArgsConstructor
public class ApiV1PaymentController {

	private final PaymentService paymentService;

	/** 거절과 결과 미확정도 200이다. 결과는 data.status로 구분한다. */
	@PostMapping("/payments")
	public ApiResponse<PaymentResponse> pay(
		@AuthenticationPrincipal LoginUser loginUser,
		@PathVariable Long orderId,
		@RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9_-]{8,64}") String idempotencyKey,
		@Valid @RequestBody PaymentRequest request) {
		return ApiResponse.ok(paymentService.pay(loginUser.getId(), orderId, idempotencyKey, request.cardToken()));
	}

	@GetMapping("/payments")
	public ApiResponse<List<PaymentResponse>> getPayments(
		@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long orderId) {
		return ApiResponse.ok(paymentService.getPayments(loginUser.getId(), orderId));
	}

	@PostMapping("/refund")
	public ApiResponse<RefundResponse> refund(
		@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long orderId) {
		return ApiResponse.ok(paymentService.refund(loginUser.getId(), orderId));
	}
}
