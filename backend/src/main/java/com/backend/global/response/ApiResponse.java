package com.backend.global.response;

/** 성공과 실패가 같은 모양인 공통 응답. 성공이면 code가 "OK"다. */
public record ApiResponse<T>(String code, String message, T data) {

	public static <T> ApiResponse<T> ok(T data) {
		return new ApiResponse<>("OK", null, data);
	}

	public static ApiResponse<Void> ok() {
		return ok(null);
	}

	public static ApiResponse<Void> error(String code, String message) {
		return new ApiResponse<>(code, message, null);
	}
}
