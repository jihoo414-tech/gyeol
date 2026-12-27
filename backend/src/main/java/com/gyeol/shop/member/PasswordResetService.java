package com.gyeol.shop.member;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.mail.MailOutbox;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 비밀번호를 잊은 회원에게 재설정 링크를 보냅니다. 여섯 자리 번호는 여러 회원에게 나눠 찍어 보면 언젠가 맞으므로,
 * 계정을 통째로 넘겨주는 여기에는 추측할 수 없는 긴 링크를 씁니다.
 */
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    static final int LINK_MINUTES = 30;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcClient jdbcClient;
    private final MailOutbox mailOutbox;
    private final MemberService memberService;
    private final MemberRepository memberRepository;
    private final EmailVerificationService emailVerificationService;
    private final LoginAttemptService loginAttemptService;

    /** 가입하지 않은 이메일이어도 똑같이 답합니다. 앞서 보낸 링크도 시간이 지날 때까지 쓸 수 있습니다. */
    @Transactional
    public void request(String email) {
        if (!mailOutbox.isEnabled()) {
            throw EmailVerificationService.mailUnavailable();
        }
        String normalized = MemberService.normalize(email);
        emailVerificationService.countMail(normalized);
        memberRepository.findByEmail(normalized).ifPresent(this::sendLink);
    }

    private void sendLink(Member member) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbcClient.sql("""
                        insert into password_reset (token_hash, member_id, expires_at)
                        values (:hash, :memberId, utc_timestamp(6) + interval :minutes minute)""")
                .param("hash", hash(token)).param("memberId", member.getId()).param("minutes", LINK_MINUTES).update();
        // 입력한 주소가 아니라 가입한 주소로 보냅니다. DB는 "é"와 "e"를 같게 보므로 둘이 다를 수 있습니다.
        // # 뒤는 서버로 보내지 않으므로 접속 기록에 토큰이 남지 않습니다.
        mailOutbox.enqueue(List.of(member.getEmail()), "[결] 비밀번호를 다시 정해 주세요", """
                아래 주소에서 새 비밀번호를 정해 주세요. %d분 동안 한 번만 쓸 수 있습니다.

                %s

                직접 요청하지 않았다면 이 메일은 무시해 주세요. 비밀번호는 바뀌지 않습니다.
                """.formatted(LINK_MINUTES, mailOutbox.link("/reset-password#token=" + token)),
                Duration.ofMinutes(LINK_MINUTES));
    }

    /**
     * 비밀번호를 바꾸고 그 회원의 모든 기기에서 로그아웃시킵니다. 메일을 받았으므로 이메일도 인증한 것으로 봅니다.
     * 같은 링크를 동시에 써도 한 번만 되도록 링크를 잠급니다.
     */
    @Transactional
    public void reset(String token, String password) {
        Long memberId = jdbcClient.sql("""
                        select member_id from password_reset
                        where token_hash = :hash and expires_at > utc_timestamp(6) for update""")
                .param("hash", hash(token)).query(Long.class).optional()
                .orElseThrow(() -> ApiException.badRequest(
                        "쓸 수 없는 링크입니다. 이미 썼거나 시간이 지났습니다. 비밀번호 찾기를 다시 해 주세요."));
        String email = memberService.resetPassword(memberId, password);
        jdbcClient.sql("delete from password_reset where member_id = :memberId").param("memberId", memberId).update();
        jdbcClient.sql("delete from SPRING_SESSION where PRINCIPAL_NAME = :email").param("email", email).update();
        loginAttemptService.clear(email);
        mailOutbox.enqueue(List.of(email), "[결] 비밀번호가 바뀌었습니다", """
                비밀번호가 바뀌어 모든 기기에서 로그아웃했습니다.

                직접 바꾸지 않았다면 바로 비밀번호를 다시 정해 주세요.
                %s
                """.formatted(mailOutbox.link("/forgot-password")));
    }

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    void deleteExpired() {
        jdbcClient.sql("delete from password_reset where expires_at <= utc_timestamp(6)").update();
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
