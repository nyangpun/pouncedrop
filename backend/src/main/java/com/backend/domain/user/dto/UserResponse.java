package com.backend.domain.user.dto;

import com.backend.domain.user.entity.AuthProvider;
import com.backend.domain.user.entity.Role;
import com.backend.domain.user.entity.User;

public record UserResponse(Long id, AuthProvider provider, String email, String nickname, Role role) {

	public static UserResponse from(User user) {
		return new UserResponse(user.getId(), user.getProvider(), user.getEmail(), user.getNickname(), user.getRole());
	}
}
