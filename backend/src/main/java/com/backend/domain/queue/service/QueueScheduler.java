package com.backend.domain.queue.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class QueueScheduler {

	private final QueueService queueService;

	@Scheduled(fixedDelayString = "${custom.queue.promotionInterval}")
	public void promote() {
		queueService.promoteAll();
	}
}
