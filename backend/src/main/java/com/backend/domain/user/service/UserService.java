package com.backend.domain.user.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.backend.domain.user.dto.SignupRequest;
import com.backend.domain.user.dto.UserResponse;
import com.backend.domain.user.entity.AuthProvider;
import com.backend.domain.user.entity.Role;
import com.backend.domain.user.entity.User;
import com.backend.domain.user.repository.UserRepository;
import com.backend.global.exception.BusinessException;
import com.backend.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

/**
 * 가입은 유니크 제약 위반을 잡아 이어서 처리해야 하므로 트랜잭션을 리포지토리 호출 단위로 둔다.
 * PostgreSQL은 한 문장이 실패하면 그 트랜잭션에서 더 조회할 수 없다.
 */
@Service
@RequiredArgsConstructor
public class UserService {

	private static final int BCRYPT_MAX_BYTES = 72;

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;

	public UserResponse signup(SignupRequest request) {
		return UserResponse.from(createLocal(request.email(), request.password(), request.nickname(), Role.USER));
	}

	public User createLocal(String email, String password, String nickname, Role role) {
		if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		String normalizedEmail = normalizeEmail(email);
		if (userRepository.findByProviderAndProviderId(AuthProvider.LOCAL, normalizedEmail).isPresent()) {
			throw new BusinessException(ErrorCode.EMAIL_DUPLICATED);
		}
		try {
			return userRepository.saveAndFlush(
				User.local(normalizedEmail, passwordEncoder.encode(password), nickname, role));
		} catch (DataIntegrityViolationException e) {
			throw new BusinessException(ErrorCode.EMAIL_DUPLICATED);
		}
	}

	/** 처음 로그인한 OAuth 회원은 바로 만든다. 동시에 두 번 들어오면 먼저 만들어진 회원을 쓴다. */
	public User findOrCreateOAuth(AuthProvider provider, String providerId, String email, String nickname) {
		return userRepository.findByProviderAndProviderId(provider, providerId)
			.orElseGet(() -> {
				try {
					return userRepository.saveAndFlush(User.oauth(provider, providerId, email, nickname));
				} catch (DataIntegrityViolationException e) {
					return userRepository.findByProviderAndProviderId(provider, providerId).orElseThrow(() -> e);
				}
			});
	}

	public UserResponse get(Long userId) {
		return userRepository.findById(userId)
			.map(UserResponse::from)
			.orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
	}

	public static String normalizeEmail(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}
}
