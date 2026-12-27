package com.backend.global.app;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

@Configuration
public class OpenApiConfig {

	@Bean
	public OpenAPI openApi() {
		return new OpenAPI().info(new Info().title("PounceDrop API").version("v1").description("""
			세션 쿠키로 로그인 상태를 유지합니다.
			GET이 아닌 요청에는 GET /api/v1/auth/csrf로 받은 토큰을 X-CSRF-TOKEN 헤더에 넣어야 합니다.
			주문과 결제에는 요청마다 새로 만든 Idempotency-Key 헤더가 필요하고, 재전송할 때는 같은 값을 씁니다.
			응답의 code가 OK가 아니면 message에 이유가 있습니다.
			"""));
	}
}
