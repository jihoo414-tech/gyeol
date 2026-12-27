package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;

import com.gyeol.shop.coupon.CouponRepository;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.product.ProductRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/** 공개 서버용 설정(application-prod.yml). 쿠키 설정은 MockMvc와 실제 서버가 달라서 실제 서버로 요청합니다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("prod")
class ProdProfileTests {

    @LocalServerPort int port;
    @Autowired MemberService memberService;
    @Autowired ProductRepository productRepository;
    @Autowired CouponRepository couponRepository;

    @Test
    void 공개_서버에는_샘플을_넣지_않고_쿠키는_HTTPS에서만_보낸다() throws Exception {
        assertThat(productRepository.count()).isZero();
        assertThat(couponRepository.count()).isZero();

        memberService.signUp("cookie@example.com", "test-pass-1", "테스터");
        String url = "http://localhost:" + port + "/api/auth";
        try (var client = HttpClient.newHttpClient()) {
            var me = client.send(HttpRequest.newBuilder(URI.create(url + "/me")).build(), BodyHandlers.discarding());
            String csrfCookie = setCookie(me, "XSRF-TOKEN");
            assertThat(csrfCookie).contains("; Secure");

            String csrf = csrfCookie.substring("XSRF-TOKEN=".length(), csrfCookie.indexOf(';'));
            var login = client.send(HttpRequest.newBuilder(URI.create(url + "/login"))
                    .header("Content-Type", "application/json")
                    .header("Cookie", "XSRF-TOKEN=" + csrf).header("X-XSRF-TOKEN", csrf)
                    .POST(BodyPublishers.ofString("""
                            {"email":"cookie@example.com","password":"test-pass-1"}""")).build(), BodyHandlers.discarding());
            assertThat(login.statusCode()).isEqualTo(200);
            assertThat(setCookie(login, "SESSION")).contains("; Secure", "; HttpOnly", "; SameSite=Lax");
        }
    }

    private static String setCookie(HttpResponse<?> response, String name) {
        return response.headers().allValues("Set-Cookie").stream()
                .filter(value -> value.startsWith(name + "=")).findFirst().orElseThrow();
    }
}
