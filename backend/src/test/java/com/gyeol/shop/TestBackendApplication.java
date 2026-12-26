package com.gyeol.shop;

import java.util.stream.Stream;
import org.springframework.boot.SpringApplication;

public class TestBackendApplication {

	public static void main(String[] args) {
		SpringApplication.from(BackendApplication::main).with(TestcontainersConfiguration.class)
			.run(Stream.concat(Stream.of(args), Stream.of(
				// 임시 DB로 켜는 개발용 서버에만 쓰는 관리자 계정입니다.
				"--app.admin.email=admin@example.com", "--app.admin.password=admin-pass-1")).toArray(String[]::new));
	}

}
