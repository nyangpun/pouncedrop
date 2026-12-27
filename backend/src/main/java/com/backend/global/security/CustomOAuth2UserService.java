package com.backend.global.security;

import java.util.Locale;
import java.util.Map;

import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import com.backend.domain.user.entity.AuthProvider;
import com.backend.domain.user.entity.User;
import com.backend.domain.user.service.UserService;

import lombok.RequiredArgsConstructor;

/** 구글/카카오 사용자 정보를 받아 회원을 찾거나 만든다. 이메일은 표시용이고 식별에는 쓰지 않는다. */
@Service
@RequiredArgsConstructor
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

	private static final int NICKNAME_MAX_LENGTH = 50;

	private final UserService userService;

	@Override
	public OAuth2User loadUser(OAuth2UserRequest userRequest) {
		OAuth2User oAuth2User = super.loadUser(userRequest);
		AuthProvider provider = AuthProvider.valueOf(
			userRequest.getClientRegistration().getRegistrationId().toUpperCase(Locale.ROOT));
		Map<String, Object> attributes = oAuth2User.getAttributes();

		String email;
		String nickname;
		if (provider == AuthProvider.KAKAO) {
			Map<?, ?> account = asMap(attributes.get("kakao_account"));
			email = asText(account.get("email"));
			nickname = asText(asMap(account.get("profile")).get("nickname"));
		} else {
			email = asText(attributes.get("email"));
			nickname = asText(attributes.get("name"));
		}

		User user = userService.findOrCreateOAuth(provider, oAuth2User.getName(), email, displayName(provider, nickname));
		return new LoginUser(user);
	}

	private String displayName(AuthProvider provider, String nickname) {
		if (nickname == null || nickname.isBlank()) {
			return provider + " 회원";
		}
		return nickname.length() > NICKNAME_MAX_LENGTH ? nickname.substring(0, NICKNAME_MAX_LENGTH) : nickname;
	}

	private Map<?, ?> asMap(Object value) {
		return value instanceof Map<?, ?> map ? map : Map.of();
	}

	private String asText(Object value) {
		return value instanceof String text ? text : null;
	}
}
