package com.backend.global.scheduling;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 테스트에서는 스케줄러를 끄고 필요한 작업을 직접 부른다. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "custom.scheduling.enabled", matchIfMissing = true)
public class SchedulingConfig {
}
