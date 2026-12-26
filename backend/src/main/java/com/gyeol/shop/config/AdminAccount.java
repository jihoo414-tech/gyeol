package com.gyeol.shop.config;

import com.gyeol.shop.member.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/** ADMIN_EMAIL과 ADMIN_PASSWORD를 넣고 켜면 관리자 계정을 만듭니다. */
@Component
@RequiredArgsConstructor
@EnableConfigurationProperties(AdminAccount.Settings.class)
public class AdminAccount implements ApplicationRunner {

    private final MemberService memberService;
    private final Settings settings;

    @ConfigurationProperties("app.admin")
    public record Settings(String email, String password) {
    }

    @Override
    public void run(ApplicationArguments args) {
        if (settings.email() == null || settings.email().isBlank()) {
            return;
        }
        if (settings.password() == null || settings.password().isBlank() || settings.password().length() < 8) {
            throw new IllegalStateException("ADMIN_PASSWORD는 8자 이상이어야 합니다.");
        }
        if (MemberService.isPasswordTooLong(settings.password())) {
            throw new IllegalStateException("ADMIN_PASSWORD가 너무 깁니다. 한글로만 쓰면 24자까지 쓸 수 있습니다.");
        }
        memberService.createAdmin(settings.email(), settings.password());
    }
}
