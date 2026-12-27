package com.gyeol.shop.member;

import com.gyeol.shop.common.ApiException;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 비밀번호를 계속 바꿔 넣어 보지 못하게 이메일마다 로그인 시도 횟수를 제한합니다.
 * 접속 주소(IP)는 앞단 서버 구성에 따라 위조할 수 있어 기준으로 쓰지 않습니다.
 */
@Service
@RequiredArgsConstructor
public class LoginAttemptService {

    static final int MAX_ATTEMPTS = 10;
    static final int WINDOW_MINUTES = 15;

    private final JdbcClient jdbcClient;

    private record Attempt(int attempts, long secondsLeft) {
    }

    /**
     * 비밀번호를 확인하기 전에 불러 한 번을 셉니다. 확인한 뒤에 세면 한꺼번에 보낸 요청이 모두 통과합니다.
     * 가입하지 않은 이메일도 똑같이 막아 가입 여부가 드러나지 않게 합니다.
     */
    @Transactional
    public void start(String email) {
        String normalized = MemberService.normalize(email);
        // MySQL은 앞에서부터 차례로 대입하므로 attempts를 먼저 정해야 바뀌기 전의 started_at을 봅니다.
        jdbcClient.sql("""
                        insert into login_attempt (email, attempts, started_at) values (:email, 1, utc_timestamp(6))
                        on duplicate key update
                          attempts = if(started_at <= utc_timestamp(6) - interval :minutes minute, 1, attempts + 1),
                          started_at = if(started_at <= utc_timestamp(6) - interval :minutes minute,
                                          utc_timestamp(6), started_at)""")
                .param("email", normalized).param("minutes", WINDOW_MINUTES).update();
        Attempt attempt = jdbcClient.sql("""
                        select attempts,
                               timestampdiff(second, utc_timestamp(6), started_at + interval :minutes minute) seconds_left
                        from login_attempt where email = :email""")
                .param("email", normalized).param("minutes", WINDOW_MINUTES).query(Attempt.class).single();
        if (attempt.attempts() > MAX_ATTEMPTS) {
            // 여기서 되돌려져도 횟수는 한도에 머물러 있어 다음 시도도 막힙니다.
            throw ApiException.tooManyRequests("로그인을 여러 번 시도해 잠시 막았습니다. %d분 뒤에 다시 시도해 주세요."
                    .formatted(attempt.secondsLeft() / 60 + 1));
        }
    }

    /** 로그인에 성공하면 처음부터 다시 셉니다. */
    public void clear(String email) {
        jdbcClient.sql("delete from login_attempt where email = :email")
                .param("email", MemberService.normalize(email)).update();
    }

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    void deleteExpired() {
        jdbcClient.sql("delete from login_attempt where started_at <= utc_timestamp(6) - interval :minutes minute")
                .param("minutes", WINDOW_MINUTES).update();
    }
}
