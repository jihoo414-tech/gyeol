package com.gyeol.shop;

import com.gyeol.shop.order.OrderService;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

	@Bean
	@ServiceConnection
	MySQLContainer mysqlContainer() {
		return new MySQLContainer(DockerImageName.parse("mysql:9.7"));
	}

	@Bean
	TestShipping testShipping(OrderService orderService, JdbcTemplate jdbcTemplate) {
		return new TestShipping(orderService, jdbcTemplate);
	}

}
