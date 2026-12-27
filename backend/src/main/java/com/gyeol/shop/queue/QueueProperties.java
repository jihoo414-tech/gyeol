package com.gyeol.shop.queue;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 값의 뜻은 application.yml에 적어 둡니다. */
@ConfigurationProperties("app.queue")
public record QueueProperties(boolean enabled, int capacity, Duration passTime, Duration goneAfter) {
}
