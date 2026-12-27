package com.backend.global.security;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.backend.domain.user.entity.AuthProvider;
import com.backend.domain.user.repository.UserRepository;
import com.backend.domain.user.service.UserService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class LoginUserDetailsService implements UserDetailsService {

	private final UserRepository userRepository;

	@Override
	public UserDetails loadUserByUsername(String email) {
		return userRepository.findByProviderAndProviderId(AuthProvider.LOCAL, UserService.normalizeEmail(email))
			.map(LoginUser::new)
			.orElseThrow(() -> new UsernameNotFoundException("회원 없음"));
	}
}
