package com.gyeol.shop;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/** 메일을 밖으로 보내지 않고 받아서 보여 주기만 하는 메일 서버. 실패도 흉내 낼 수 있습니다. */
@TestConfiguration(proxyBeanMethods = false)
public class MailpitConfiguration {

	/** MySQL 컨테이너와 타입으로 구분되게 클래스를 따로 둡니다. */
	public static class MailpitContainer extends GenericContainer<MailpitContainer> {

		static final int SMTP = 1025;
		static final int WEB = 8025;

		MailpitContainer() {
			super("axllent/mailpit:v1.35.1");
			withEnv("MP_ENABLE_CHAOS", "true");
			withExposedPorts(SMTP, WEB);
			waitingFor(Wait.forHttp("/readyz").forPort(WEB));
		}

		public int getSmtpPort() {
			return getMappedPort(SMTP);
		}

		public String getWebUrl() {
			return "http://" + getHost() + ":" + getMappedPort(WEB);
		}

	}

	@Bean
	MailpitContainer mailpitContainer() {
		return new MailpitContainer();
	}

	@Bean
	DynamicPropertyRegistrar mailProperties(MailpitContainer mailpit) {
		return registry -> {
			registry.add("spring.mail.host", mailpit::getHost);
			registry.add("spring.mail.port", mailpit::getSmtpPort);
		};
	}

}
