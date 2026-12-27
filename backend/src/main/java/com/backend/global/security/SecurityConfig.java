package com.backend.global.security;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.backend.global.exception.ErrorCode;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

	private final String frontUrl;

	public SecurityConfig(@Value("${custom.site.frontUrl}") String frontUrl) {
		this.frontUrl = frontUrl;
	}

	@Bean
	public SecurityFilterChain baseSecurityFilterChain(HttpSecurity http, SecurityResponseWriter writer,
		CustomOAuth2UserService oAuth2UserService) throws Exception {
		http
			.authorizeHttpRequests(authorize -> authorize
				.requestMatchers("/error", "/api/v1/auth/csrf").permitAll()
				// API 문서. prod 프로필에서는 springdoc을 꺼서 주소 자체가 없다
				.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
				.requestMatchers(HttpMethod.POST, "/api/v1/users").permitAll()
				.requestMatchers(HttpMethod.GET, "/api/v1/products", "/api/v1/products/{id}").permitAll()
				.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
				.anyRequest().authenticated())
			.formLogin(form -> form
				.loginProcessingUrl("/api/v1/auth/login")
				.usernameParameter("email")
				.successHandler((request, response, authentication) -> writer.ok(response))
				.failureHandler((request, response, e) -> writer.error(response, ErrorCode.LOGIN_FAILED)))
			.oauth2Login(oauth2 -> oauth2
				.userInfoEndpoint(userInfo -> userInfo.userService(oAuth2UserService))
				.successHandler((request, response, authentication) -> response.sendRedirect(frontUrl))
				.failureHandler((request, response, e) -> response.sendRedirect(frontUrl + "/login?error=oauth")))
			.logout(logout -> logout
				.logoutUrl("/api/v1/auth/logout")
				.logoutSuccessHandler((request, response, authentication) -> writer.ok(response)))
			.exceptionHandling(exception -> exception
				.authenticationEntryPoint((request, response, e) -> writer.error(response, ErrorCode.LOGIN_REQUIRED))
				.accessDeniedHandler((request, response, e) -> writer.error(response, ErrorCode.ACCESS_DENIED)))
			.cors(cors -> cors.configurationSource(corsConfigurationSource()));

		return http.build();
	}

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	public CorsConfigurationSource corsConfigurationSource() {
		CorsConfiguration configuration = new CorsConfiguration();
		configuration.setAllowedOrigins(List.of(frontUrl));
		configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE"));
		configuration.setAllowCredentials(true);
		configuration.setAllowedHeaders(List.of("*"));

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/**", configuration);
		return source;
	}
}
