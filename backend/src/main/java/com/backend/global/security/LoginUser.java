package com.backend.global.security;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.user.OAuth2User;

import com.backend.domain.user.entity.User;

import lombok.Getter;

/** 이메일 로그인과 OAuth 로그인이 함께 쓰는 세션 사용자. 세션에는 필요한 값만 담는다. */
@Getter
public class LoginUser implements UserDetails, OAuth2User, CredentialsContainer {

	private final Long id;
	private final List<GrantedAuthority> authorities;
	private String password;

	public LoginUser(User user) {
		this.id = user.getId();
		this.authorities = List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()));
		this.password = user.getPassword();
	}

	@Override
	public Collection<? extends GrantedAuthority> getAuthorities() {
		return authorities;
	}

	@Override
	public String getUsername() {
		return id.toString();
	}

	@Override
	public String getName() {
		return id.toString();
	}

	@Override
	public Map<String, Object> getAttributes() {
		return Map.of("id", id);
	}

	@Override
	public void eraseCredentials() {
		this.password = null;
	}
}
