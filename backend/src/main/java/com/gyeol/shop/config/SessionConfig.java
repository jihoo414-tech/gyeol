package com.gyeol.shop.config;

import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.GenericConversionService;
import org.springframework.core.serializer.support.DeserializingConverter;
import org.springframework.core.serializer.support.SerializationFailedException;
import org.springframework.core.serializer.support.SerializingConverter;
import org.springframework.session.config.SessionRepositoryCustomizer;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.session.jdbc.config.annotation.web.http.EnableJdbcHttpSession;

/** 세션을 DB에 저장해 서버를 다시 켜도 로그인을 유지합니다. */
@Slf4j
@Configuration
@EnableJdbcHttpSession
public class SessionConfig {

    /** 저장소 빈을 직접 만들면 Spring Boot가 세션 시간을 넣어 주지 않으므로 설정 파일의 값을 여기서 넣습니다. */
    @Bean
    SessionRepositoryCustomizer<JdbcIndexedSessionRepository> sessionTimeout(
            @Value("${server.servlet.session.timeout}") Duration timeout) {
        return repository -> repository.setDefaultMaxInactiveInterval(timeout);
    }

    @Bean
    @Primary
    ThrottledSessionRepository<?> throttledSessionRepository(JdbcIndexedSessionRepository repository) {
        return new ThrottledSessionRepository<>(repository);
    }

    /**
     * LoginMember나 라이브러리가 바뀌어 예전 세션을 읽지 못하면 로그인하지 않은 것으로 봅니다.
     * 그대로 두면 그 회원의 모든 요청이 500으로 실패합니다. Spring Session이 이 이름의 빈을 찾아 씁니다.
     */
    @Bean
    ConversionService springSessionConversionService() {
        var deserializer = new DeserializingConverter(getClass().getClassLoader());
        var service = new GenericConversionService();
        service.addConverter(Object.class, byte[].class, new SerializingConverter());
        service.addConverter(byte[].class, Object.class, bytes -> {
            try {
                return deserializer.convert(bytes);
            } catch (SerializationFailedException e) {
                log.info("예전 형식의 세션을 읽지 못해 로그아웃된 것으로 처리합니다. {}", e.getMostSpecificCause().toString());
                return null;
            }
        });
        return service;
    }
}
