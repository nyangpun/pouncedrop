package com.backend.failure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.backend.domain.order.repository.OrderRepository;
import com.backend.domain.order.service.OrderExpirationService;
import com.backend.domain.order.service.OrderExpirer;

class ExpirationFailureTests {

	@Test
	void oneFailureDoesNotStopOthers() {
		OrderRepository orderRepository = mock(OrderRepository.class);
		OrderExpirer orderExpirer = mock(OrderExpirer.class);
		when(orderRepository.findOverdueIds(any(), any(), any(), any())).thenReturn(List.of(1L, 2L, 3L));
		when(orderExpirer.expire(1L)).thenReturn(true);
		when(orderExpirer.expire(2L)).thenThrow(new IllegalStateException("DB 오류"));
		when(orderExpirer.expire(3L)).thenReturn(true);

		assertThat(new OrderExpirationService(orderRepository, orderExpirer, Clock.systemUTC()).expireOverdue())
			.isEqualTo(2);
	}
}
