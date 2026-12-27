package com.backend.domain.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SignupRequest(
	@NotBlank @Email @Size(max = 255) String email,
	// BCrypt는 72바이트까지만 쓴다
	@NotBlank @Size(min = 8, max = 64) String password,
	@NotBlank @Size(max = 50) String nickname
) {
}
