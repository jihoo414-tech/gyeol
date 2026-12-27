package com.gyeol.shop.member;

import com.gyeol.shop.common.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 이메일마다 정한 시간 안에 몇 번까지만 하도록 셉니다. table에는 email, attempts, started_at이 있어야 합니다. */
record AttemptCounter(JdbcClient jdbcClient, String table, int maxAttempts, int windowMinutes) {

    private record Attempt(int attempts, long secondsLeft) {
    }

    /**
     * 한 번을 세고, 한도를 넘었으면 거절합니다. 트랜잭션 안에서 불러야 합니다.
     * 거절하면서 되돌려져도 횟수는 한도에 머물러 있어 다음 시도도 막힙니다.
     */
    void add(String email, String tooMany) {
        String normalized = MemberService.normalize(email);
        // MySQL은 앞에서부터 차례로 대입하므로 attempts를 먼저 정해야 바뀌기 전의 started_at을 봅니다.
        jdbcClient.sql("""
                        insert into %s (email, attempts, started_at) values (:email, 1, utc_timestamp(6))
                        on duplicate key update
                          attempts = if(started_at <= utc_timestamp(6) - interval :minutes minute, 1, attempts + 1),
                          started_at = if(started_at <= utc_timestamp(6) - interval :minutes minute,
                                          utc_timestamp(6), started_at)""".formatted(table))
                .param("email", normalized).param("minutes", windowMinutes).update();
        Attempt attempt = jdbcClient.sql("""
                        select attempts,
                               timestampdiff(second, utc_timestamp(6), started_at + interval :minutes minute) seconds_left
                        from %s where email = :email""".formatted(table))
                .param("email", normalized).param("minutes", windowMinutes).query(Attempt.class).single();
        if (attempt.attempts() > maxAttempts) {
            throw ApiException.tooManyRequests("%s %d분 뒤에 다시 시도해 주세요."
                    .formatted(tooMany, attempt.secondsLeft() / 60 + 1));
        }
    }

    void clear(String email) {
        jdbcClient.sql("delete from %s where email = :email".formatted(table))
                .param("email", MemberService.normalize(email)).update();
    }

    void deleteExpired() {
        jdbcClient.sql("delete from %s where started_at <= utc_timestamp(6) - interval :minutes minute".formatted(table))
                .param("minutes", windowMinutes).update();
    }
}
