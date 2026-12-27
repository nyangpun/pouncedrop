package com.backend.domain.order.dto;

public record AdminOrderResponse(OrderResponse order, Long userId, String nickname) {
}
