package com.gyeol.shop.queue;

import io.lettuce.core.ClientOptions.DisconnectedBehavior;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.redis.autoconfigure.LettuceClientOptionsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(QueueProperties.class)
class QueueConfig {

    /** Redis가 꺼지면 다시 연결될 때까지 요청을 쌓아 두지 않고 바로 실패시켜, 대기열 없이 주문을 받습니다. */
    @Bean
    LettuceClientOptionsBuilderCustomizer failFastWhenDisconnected() {
        return options -> options.disconnectedBehavior(DisconnectedBehavior.REJECT_COMMANDS);
    }
}
