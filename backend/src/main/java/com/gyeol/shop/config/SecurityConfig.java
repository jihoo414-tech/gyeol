package com.gyeol.shop.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityContextRepository contextRepository,
            @Value("${server.servlet.session.cookie.secure:false}") boolean secureCookie) {
        var csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepository.setCookieCustomizer(cookie -> cookie.secure(secureCookie));
        return http
                .authorizeHttpRequests(auth -> auth
                        // 관리용 포트에서만 열리고, 고객용 포트에는 이 주소가 없습니다.
                        .requestMatchers(EndpointRequest.to("health", "prometheus")).permitAll()
                        // 아래 스냅 공개 규칙보다 먼저 와야 합니다.
                        .requestMatchers("/api/snaps/mine").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/products/**", "/api/brands/**", "/api/rankings",
                                "/api/coupons", "/api/images/**", "/api/snaps/**").permitAll()
                        // 순서 확인은 추측할 수 없는 대기표로 하므로 세션을 읽지 않습니다. 세션은 DB에 있어 몰리면 부담이 됩니다.
                        .requestMatchers(HttpMethod.GET, "/api/queue/*/tickets/*").permitAll()
                        .requestMatchers(HttpMethod.HEAD, "/api/images/**").permitAll()
                        .requestMatchers("/api/auth/**", "/error").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                // 브라우저 앱은 XSRF-TOKEN 쿠키 값을 X-XSRF-TOKEN 헤더로 돌려보냅니다.
                .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfRepository))
                .securityContext(context -> context.securityContextRepository(contextRepository))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .logout(logout -> logout
                        .logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .requestCache(cache -> cache.disable())
                .build();
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) {
        return configuration.getAuthenticationManager();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
