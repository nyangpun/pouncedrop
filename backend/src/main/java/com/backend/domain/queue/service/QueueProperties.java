package com.backend.domain.queue.service;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param capacity         상품 하나에 동시에 입장할 수 있는 인원
 * @param entryTtl         입장한 뒤 주문할 수 있는 시간
 * @param heartbeatTimeout 이 시간 동안 순번을 조회하지 않으면 나간 것으로 본다
 */
@ConfigurationProperties("custom.queue")
public record QueueProperties(int capacity, Duration entryTtl, Duration heartbeatTimeout) {
}
