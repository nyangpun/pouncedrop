package com.backend.failure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

import com.backend.domain.order.dto.OrderCreateRequest;
import com.backend.domain.order.dto.OrderResponse;
import com.backend.domain.order.entity.OrderStatus;
import com.backend.domain.order.service.OrderService;
import com.backend.domain.order.service.QueuedOrderService;
import com.backend.domain.product.service.ProductService;
import com.backend.domain.queue.service.QueueService;

/** 주문 저장 앞뒤의 정확한 순간에 Redis가 멈추는 상황은 컨테이너로 만들기 어려워 mock으로 확인한다. */
class QueueReleaseFailureTests {

	private final OrderService orderService = mock(OrderService.class);
	private final QueueService queueService = mock(QueueService.class);
	private final QueuedOrderService queuedOrderService = new QueuedOrderService(orderService, queueService,
		mock(ProductService.class));
	private final OrderCreateRequest request = new OrderCreateRequest(1L, 1);

	@Test
	void savedOrderSucceedsEvenIfPlaceCannotBeReleased() {
		OrderResponse saved = new OrderResponse(10L, 1L, "상품", 1, 1, 1, OrderStatus.PENDING_PAYMENT,
			Instant.EPOCH, Instant.EPOCH);
		when(orderService.findExisting(1L, "key", request)).thenReturn(Optional.empty());
		when(orderService.place(1L, "key", request)).thenReturn(saved);
		doThrow(new QueryTimeoutException("redis")).when(queueService).leave(1L, 1L);

		assertThat(queuedOrderService.place(1L, "key", "token", request)).isEqualTo(saved);
	}

	@Test
	void orderIsNotSavedIfTokenCannotBeVerified() {
		when(orderService.findExisting(1L, "key", request)).thenReturn(Optional.empty());
		doThrow(new QueryTimeoutException("redis")).when(queueService).verifyEntry(1L, 1L, "token");

		assertThatThrownBy(() -> queuedOrderService.place(1L, "key", "token", request))
			.isInstanceOf(QueryTimeoutException.class);
		verify(orderService, never()).place(anyLong(), any(), any());
	}
}
