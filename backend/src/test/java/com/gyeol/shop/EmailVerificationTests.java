package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.member.MemberService;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** 메일을 쓰는 서버의 가입 인증과 비밀번호 찾기. 메일을 보내지 않고 저장된 본문에서 번호와 링크를 읽습니다. */
@Import({TestcontainersConfiguration.class, MailpitConfiguration.class})
@SpringBootTest(properties = "app.mail.poll-interval=1d")
@AutoConfigureMockMvc
class EmailVerificationTests {

    private static final String PASSWORD = "test-pass-1";

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired JdbcClient jdbcClient;

    @Test
    void 메일로_받은_인증번호를_넣어야_가입된다() throws Exception {
        String email = email();
        signUp(email, null).andExpect(status().isAccepted()).andExpect(jsonPath("$.codeSent").value(true));
        login(email, PASSWORD).andExpect(status().isUnauthorized());

        String code = lastCode(email);
        signUp(email, wrong(code)).andExpect(status().isBadRequest());
        signUp(email, " " + code + " ").andExpect(status().isCreated()).andExpect(jsonPath("$.codeSent").value(false));
        var session = login(email, PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getCookie("SESSION");
        mvc.perform(get("/api/email-verification").cookie(session)).andExpect(jsonPath("$.verified").value(true));
        // 쓴 번호는 다시 쓸 수 없습니다.
        signUp(email, code).andExpect(status().isBadRequest());
    }

    @Test
    void 다섯_번_틀리거나_시간이_지난_번호는_쓸_수_없고_다시_받으면_된다() throws Exception {
        String email = email();
        signUp(email, null);
        String code = lastCode(email);
        for (int i = 0; i < 5; i++) {
            signUp(email, wrong(code)).andExpect(jsonPath("$.message", containsString("올바르지 않습니다")));
        }
        signUp(email, code).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("다시 받아")));

        signUp(email, null);
        code = lastCode(email);
        jdbcClient.sql("update email_code set expires_at = expires_at - interval 10 minute where email = :email")
                .param("email", email).update();
        signUp(email, code).andExpect(status().isBadRequest());

        signUp(email, null);
        signUp(email, lastCode(email)).andExpect(status().isCreated());
    }

    @Test
    void 번호를_한꺼번에_찍어도_다섯_번까지만_확인한다() throws Exception {
        String email = email();
        signUp(email, null);
        String wrong = wrong(lastCode(email));
        var tasks = new ArrayList<Callable<String>>();
        for (int i = 0; i < 20; i++) {
            tasks.add(() -> signUp(email, wrong).andReturn().getResponse().getContentAsString());
        }
        int checked = 0;
        try (var pool = Executors.newFixedThreadPool(10)) {
            for (var future : pool.invokeAll(tasks)) {
                checked += future.get().contains("올바르지 않습니다") ? 1 : 0;
            }
        }
        assertThat(checked).isEqualTo(5);
    }

    @Test
    void 가입한_이메일로_다시_가입하면_화면은_같고_주인에게만_알린다() throws Exception {
        String email = member();
        signUp(email.toUpperCase(), null).andExpect(status().isAccepted()).andExpect(jsonPath("$.codeSent").value(true));
        assertThat(bodies(email)).singleElement().asString().contains("이미 가입").contains("/forgot-password");
        signUp(email, "123456").andExpect(status().isBadRequest());
        login(email, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void 한_이메일에는_한_시간에_다섯_통까지만_보낸다() throws Exception {
        String member = member();
        String stranger = email();
        for (String email : List.of(member, stranger)) {
            for (int i = 0; i < 3; i++) {
                requestReset(email).andExpect(status().isNoContent());
            }
            for (int i = 0; i < 2; i++) {
                signUp(email, null).andExpect(status().isAccepted());
            }
            requestReset(email).andExpect(status().isTooManyRequests());
            signUp(email, null).andExpect(status().isTooManyRequests());
        }
        assertThat(bodies(member)).hasSize(5);
        // 가입하지 않은 이메일로는 재설정 메일을 보내지 않습니다.
        assertThat(bodies(stranger)).hasSize(2);
    }

    @Test
    void 비밀번호를_다시_정하면_모든_기기에서_로그아웃하고_링크는_한_번만_쓴다() throws Exception {
        String email = member();
        var phone = sessionOf(email);
        var laptop = sessionOf(email);
        var other = sessionOf(member());
        for (int i = 0; i < 11; i++) {
            login(email, "wrong-pass");
        }
        requestReset(email).andExpect(status().isNoContent());
        requestReset(email).andExpect(status().isNoContent());
        // 두 번 요청해도 먼저 온 링크를 쓸 수 있고, 하나를 쓰면 나머지도 못 씁니다.
        var tokens = bodies(email).stream().map(body -> find("#token=(\\S+)", body)).toList();
        assertThat(tokens).hasSize(2).doesNotHaveDuplicates();
        reset(tokens.getFirst(), "short").andExpect(status().isBadRequest());
        reset(tokens.getFirst(), "가".repeat(25)).andExpect(status().isBadRequest());
        reset(tokens.getFirst(), "new-pass-1").andExpect(status().isNoContent());
        for (String token : tokens) {
            reset(token, "new-pass-2").andExpect(status().isBadRequest());
        }

        for (Cookie session : List.of(phone, laptop)) {
            mvc.perform(get("/api/cart").cookie(session)).andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/api/cart").cookie(other)).andExpect(status().isOk());
        // 여러 번 틀려 막혔던 로그인도 풀립니다.
        login(email, PASSWORD).andExpect(status().isUnauthorized());
        login(email, "new-pass-1").andExpect(status().isOk());
        assertThat(bodies(email)).last().asString().contains("비밀번호가 바뀌어");
        assertThat(verified(email)).isTrue();
    }

    @Test
    void 시간이_지난_재설정_링크는_쓸_수_없다() throws Exception {
        String email = member();
        requestReset(email);
        jdbcClient.sql("update password_reset set expires_at = expires_at - interval 30 minute").update();
        reset(find("#token=(\\S+)", bodies(email).getFirst()), "new-pass-1").andExpect(status().isBadRequest());
        login(email, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void 이미_가입한_회원은_나중에_인증한다() throws Exception {
        String email = member();
        var member = user(memberService.loadUserByUsername(email));
        mvc.perform(get("/api/email-verification")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/email-verification").with(member))
                .andExpect(jsonPath("$.verified").value(false)).andExpect(jsonPath("$.available").value(true));
        mvc.perform(post("/api/email-verification").with(member).with(csrf())).andExpect(status().isNoContent());
        String code = lastCode(email);
        confirm(member(), code).andExpect(status().isBadRequest());
        confirm(email, wrong(code)).andExpect(status().isBadRequest());
        assertThat(verified(email)).isFalse();
        confirm(email, code).andExpect(status().isNoContent());
        assertThat(verified(email)).isTrue();
        mvc.perform(post("/api/email-verification").with(member).with(csrf())).andExpect(status().isConflict());
    }

    private ResultActions confirm(String email, String code) throws Exception {
        return mvc.perform(post("/api/email-verification/confirm").with(user(memberService.loadUserByUsername(email)))
                .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"%s\"}".formatted(code)));
    }

    private ResultActions signUp(String email, String code) throws Exception {
        return send("/api/auth/signup", """
                {"email":"%s","password":"%s","name":"테스터","code":%s}""".formatted(email, PASSWORD,
                code == null ? "null" : "\"" + code + "\""));
    }

    private ResultActions login(String email, String password) throws Exception {
        return send("/api/auth/login", "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password));
    }

    private ResultActions requestReset(String email) throws Exception {
        return send("/api/auth/password-reset", "{\"email\":\"%s\"}".formatted(email));
    }

    private ResultActions reset(String token, String password) throws Exception {
        return send("/api/auth/password-reset/confirm",
                "{\"token\":\"%s\",\"password\":\"%s\"}".formatted(token, password));
    }

    private ResultActions send(String url, String body) throws Exception {
        return mvc.perform(post(url).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private Cookie sessionOf(String email) throws Exception {
        return login(email, PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getCookie("SESSION");
    }

    private boolean verified(String email) {
        return jdbcClient.sql("select email_verified_at is not null from member where email = :email")
                .param("email", email).query(Boolean.class).single();
    }

    private List<String> bodies(String email) {
        return jdbcClient.sql("select body from mail_message where recipient = :email order by id")
                .param("email", email).query(String.class).list();
    }

    private String lastCode(String email) {
        return find("인증번호: (\\d{6})", bodies(email).getLast());
    }

    private static String find(String pattern, String body) {
        var matcher = Pattern.compile(pattern).matcher(body);
        assertThat(matcher.find()).as(body).isTrue();
        return matcher.group(1);
    }

    private static String wrong(String code) {
        return code.equals("000000") ? "000001" : "000000";
    }

    /** 이메일을 인증하지 않은 회원 */
    private String member() {
        String email = email();
        memberService.signUp(email, PASSWORD, "테스터");
        return email;
    }

    private static String email() {
        return UUID.randomUUID() + "@example.com";
    }
}
