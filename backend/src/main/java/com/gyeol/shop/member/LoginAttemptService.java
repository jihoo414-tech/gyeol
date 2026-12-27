package com.gyeol.shop.member;

import java.util.concurrent.TimeUnit;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 비밀번호를 계속 바꿔 넣어 보지 못하게 이메일마다 로그인 시도 횟수를 제한합니다.
 * 접속 주소(IP)는 앞단 서버 구성에 따라 위조할 수 있어 기준으로 쓰지 않습니다.
 */
@Service
public class LoginAttemptService {

    static final int MAX_ATTEMPTS = 10;
    static final int WINDOW_MINUTES = 15;

    private final AttemptCounter counter;

    LoginAttemptService(JdbcClient jdbcClient) {
        counter = new AttemptCounter(jdbcClient, "login_attempt", MAX_ATTEMPTS, WINDOW_MINUTES);
    }

    /**
     * 비밀번호를 확인하기 전에 불러 한 번을 셉니다. 확인한 뒤에 세면 한꺼번에 보낸 요청이 모두 통과합니다.
     * 가입하지 않은 이메일도 똑같이 막아 가입 여부가 드러나지 않게 합니다.
     */
    @Transactional
    public void start(String email) {
        counter.add(email, "로그인을 여러 번 시도해 잠시 막았습니다.");
    }

    /** 로그인에 성공하거나 비밀번호를 바꾸면 처음부터 다시 셉니다. */
    public void clear(String email) {
        counter.clear(email);
    }

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    void deleteExpired() {
        counter.deleteExpired();
    }
}
