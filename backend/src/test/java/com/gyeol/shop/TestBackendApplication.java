package com.gyeol.shop;

import com.gyeol.shop.MailpitConfiguration.MailpitContainer;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

public class TestBackendApplication {

	public static void main(String[] args) {
		SpringApplication.from(BackendApplication::main)
			.with(TestcontainersConfiguration.class, MailpitConfiguration.class, MailpitPort.class)
			.run(Stream.concat(Stream.of(args), Stream.of(
				// 임시 DB로 켜는 개발용 서버에만 쓰는 관리자 계정입니다.
				"--app.admin.email=admin@example.com", "--app.admin.password=admin-pass-1",
				// 가입할 때마다 인증번호를 기다리므로 메일을 더 자주 보냅니다.
				"--app.mail.poll-interval=500ms",
				// 희망 가격 알림을 바로 확인할 수 있게 자주 계산합니다.
				"--app.price-alert.check-interval=2s")).toArray(String[]::new));
	}

	/** 받은 메일을 http://localhost:8025 에서 볼 수 있게 포트를 고정합니다. */
	@TestConfiguration(proxyBeanMethods = false)
	static class MailpitPort {

		@Bean
		static BeanPostProcessor fixMailpitPort() {
			return new BeanPostProcessor() {
				@Override
				public Object postProcessBeforeInitialization(Object bean, String name) {
					if (bean instanceof MailpitContainer mailpit) {
						mailpit.setPortBindings(List.of("127.0.0.1:8025:" + MailpitContainer.WEB));
					}
					return bean;
				}
			};
		}

	}

}
