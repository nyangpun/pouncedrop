package com.backend.global.validation;

import java.io.IOException;

import org.springframework.boot.jackson.JsonComponent;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.deser.std.StringDeserializer;

/** PostgreSQL이 저장하지 못하는 NUL 문자를 요청을 읽는 단계에서 거절한다. 응답은 400이다. */
@JsonComponent
public class SafeStringDeserializer extends StringDeserializer {

	@Override
	public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
		String value = super.deserialize(parser, context);
		if (value != null && value.indexOf('\0') >= 0) {
			context.reportInputMismatch(String.class, "NUL 문자는 쓸 수 없습니다");
		}
		return value;
	}
}
