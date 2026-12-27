package com.backend.domain.user.entity;

import com.backend.global.entity.BaseTimeEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 회원은 provider + providerId로 식별한다. 이메일 가입 회원의 providerId는 이메일이다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "users", uniqueConstraints = @UniqueConstraint(
	name = "uk_users_provider", columnNames = {"provider", "provider_id"}))
public class User extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private AuthProvider provider;

	@Column(nullable = false)
	private String providerId;

	private String email;

	// OAuth 회원은 비밀번호가 없다
	private String password;

	@Column(nullable = false, length = 50)
	private String nickname;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private Role role;

	private User(AuthProvider provider, String providerId, String email, String password, String nickname, Role role) {
		this.provider = provider;
		this.providerId = providerId;
		this.email = email;
		this.password = password;
		this.nickname = nickname;
		this.role = role;
	}

	public static User local(String email, String encodedPassword, String nickname, Role role) {
		return new User(AuthProvider.LOCAL, email, email, encodedPassword, nickname, role);
	}

	public static User oauth(AuthProvider provider, String providerId, String email, String nickname) {
		return new User(provider, providerId, email, null, nickname, Role.USER);
	}
}
