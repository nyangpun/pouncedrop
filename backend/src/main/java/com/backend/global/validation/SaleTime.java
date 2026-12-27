package com.backend.global.validation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.Instant;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/** DB에 저장할 수 없을 만큼 극단적인 시각을 막는다. */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = SaleTime.Validator.class)
public @interface SaleTime {

	String message() default "2000년부터 2100년 사이여야 합니다";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	class Validator implements ConstraintValidator<SaleTime, Instant> {

		private static final Instant MIN = Instant.parse("2000-01-01T00:00:00Z");
		private static final Instant MAX = Instant.parse("2100-01-01T00:00:00Z");

		@Override
		public boolean isValid(Instant value, ConstraintValidatorContext context) {
			return value == null || (!value.isBefore(MIN) && value.isBefore(MAX));
		}
	}
}
