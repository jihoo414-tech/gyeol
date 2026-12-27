package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.member.MemberService;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** 로그인 제한과 세션 저장. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class LoginTests {

    private static final String PASSWORD = "test-pass-1";

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired JdbcClient jdbcClient;

    @Test
    void 열_번_틀리면_맞는_비밀번호도_막고_시간이_지나면_풀린다() throws Exception {
        String email = member("limit");
        for (int i = 0; i < 10; i++) {
            login(email, "wrong-pass").andExpect(status().isUnauthorized());
        }
        login(email, PASSWORD).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message", containsString("15분 뒤")));
        // DB가 같은 주소로 보는 이메일도 함께 막습니다.
        login(email.toUpperCase().replace("LIMIT", "LÍMIT"), PASSWORD).andExpect(status().isTooManyRequests());
        login(member("other"), PASSWORD).andExpect(status().isOk());

        jdbcClient.sql("update login_attempt set started_at = started_at - interval 15 minute where email = :email")
                .param("email", email).update();
        login(email, "wrong-pass").andExpect(status().isUnauthorized());
        login(email, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void 로그인하면_횟수를_처음부터_센다() throws Exception {
        String email = member("reset");
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 9; i++) {
                login(email, "wrong-pass").andExpect(status().isUnauthorized());
            }
            login(email, PASSWORD).andExpect(status().isOk());
        }
    }

    @Test
    void 가입하지_않은_이메일도_똑같이_막는다() throws Exception {
        String email = "nobody-" + UUID.randomUUID() + "@example.com";
        for (int i = 0; i < 10; i++) {
            login(email, "wrong-pass").andExpect(status().isUnauthorized());
        }
        login(email, "wrong-pass").andExpect(status().isTooManyRequests());
    }

    @Test
    void 한꺼번에_시도해도_열_번까지만_확인한다() throws Exception {
        String email = member("burst");
        var tasks = new ArrayList<Callable<Integer>>();
        for (int i = 0; i < 40; i++) {
            tasks.add(() -> login(email, "wrong-pass").andReturn().getResponse().getStatus());
        }
        var statuses = new ArrayList<Integer>();
        try (var pool = Executors.newFixedThreadPool(20)) {
            for (var future : pool.invokeAll(tasks)) {
                statuses.add(future.get());
            }
        }
        // 처음 넣는 순간이 겹치면 DB가 일부를 409로 되돌릴 수 있습니다. 그 요청은 비밀번호를 확인하지 않습니다.
        assertThat(statuses).isSubsetOf(401, 409, 429);
        assertThat(statuses.stream().filter(status -> status == 401)).hasSizeLessThanOrEqualTo(10);
    }

    @Test
    void 메일을_쓰지_않는_서버에서는_비밀번호_찾기와_이메일_인증을_할_수_없다고_알린다() throws Exception {
        String email = member("nomail");
        mvc.perform(post("/api/auth/password-reset").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"%s"}""".formatted(email)))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.message", containsString("메일")));
        var session = login(email, PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getCookie("SESSION");
        mvc.perform(get("/api/email-verification").cookie(session)).andExpect(jsonPath("$.available").value(false));
        mvc.perform(post("/api/email-verification").cookie(session).with(csrf()))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void 이메일이_길어도_로그인하고_읽지_못하는_세션은_로그아웃으로_본다() throws Exception {
        String email = "a".repeat(60) + "@" + "b".repeat(60) + "." + "c".repeat(60) + ".com";
        memberService.signUp(email, PASSWORD, "테스터");
        var session = login(email, PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getCookie("SESSION");
        mvc.perform(get("/api/auth/me").cookie(session)).andExpect(jsonPath("$.email").value(email));

        jdbcClient.sql("""
                        update SPRING_SESSION_ATTRIBUTES a join SPRING_SESSION s on s.PRIMARY_ID = a.SESSION_PRIMARY_ID
                        set a.ATTRIBUTE_BYTES = 'old' where s.PRINCIPAL_NAME = :email""")
                .param("email", email).update();
        mvc.perform(get("/api/auth/me").cookie(session)).andExpect(status().isNoContent());
        mvc.perform(get("/api/cart").cookie(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void 접속_시각은_5분에_한_번만_저장하고_로그아웃하면_바로_끝난다() throws Exception {
        String email = member("session");
        var session = login(email, PASSWORD).andReturn().getResponse().getCookie("SESSION");
        long loggedInAt = lastAccess(email);
        Thread.sleep(5);
        mvc.perform(get("/api/auth/me").cookie(session)).andExpect(status().isOk());
        assertThat(lastAccess(email)).isEqualTo(loggedInAt);

        jdbcClient.sql("""
                        update SPRING_SESSION set LAST_ACCESS_TIME = LAST_ACCESS_TIME - 300000,
                          EXPIRY_TIME = EXPIRY_TIME - 300000 where PRINCIPAL_NAME = :email""")
                .param("email", email).update();
        mvc.perform(get("/api/auth/me").cookie(session)).andExpect(status().isOk());
        assertThat(lastAccess(email)).isGreaterThan(loggedInAt);
        assertThat(jdbcClient.sql("""
                        select (EXPIRY_TIME - LAST_ACCESS_TIME) / 60000 from SPRING_SESSION where PRINCIPAL_NAME = :email""")
                .param("email", email).query(Integer.class).single()).isEqualTo(120);

        mvc.perform(post("/api/auth/logout").cookie(session).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").cookie(session)).andExpect(jsonPath("$").doesNotExist());
        mvc.perform(get("/api/cart").cookie(session)).andExpect(status().isUnauthorized());
    }

    private long lastAccess(String email) {
        return jdbcClient.sql("select LAST_ACCESS_TIME from SPRING_SESSION where PRINCIPAL_NAME = :email")
                .param("email", email).query(Long.class).single();
    }

    private String member(String prefix) {
        String email = prefix + "-" + UUID.randomUUID() + "@example.com";
        memberService.signUp(email, PASSWORD, "테스터");
        return email;
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"%s"}""".formatted(email, password)));
    }
}
