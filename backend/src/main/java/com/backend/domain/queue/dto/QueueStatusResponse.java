package com.backend.domain.queue.dto;

import java.time.Instant;

/** WAITING이면 position과 waitingCount가, ENTERED이면 token과 expiresAt이 채워진다. */
public record QueueStatusResponse(State state, Long position, Long waitingCount, String token, Instant expiresAt) {

	public enum State {
		NONE, WAITING, ENTERED
	}

	public static QueueStatusResponse none() {
		return new QueueStatusResponse(State.NONE, null, null, null, null);
	}

	public static QueueStatusResponse waiting(long position, long waitingCount) {
		return new QueueStatusResponse(State.WAITING, position, waitingCount, null, null);
	}

	public static QueueStatusResponse entered(String token, Instant expiresAt) {
		return new QueueStatusResponse(State.ENTERED, null, null, token, expiresAt);
	}
}
