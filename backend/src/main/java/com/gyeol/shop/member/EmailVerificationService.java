package com.gyeol.shop.member;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.mail.MailOutbox;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 메일로 보낸 인증번호로 이메일이 본인 것인지 확인합니다. 메일 서버(MAIL_HOST)가 없으면 확인하지 않고 가입시키고,
 * 그 회원은 인증하지 않은 회원으로 남습니다.
 */
@Service
public class EmailVerificationService {

    static final int CODE_MINUTES = 10;
    /** 인증번호 하나를 틀릴 수 있는 횟수 */
    static final int MAX_WRONG = 5;
    /** 남의 메일함을 채우지 못하게, 인증번호와 비밀번호 재설정 메일을 합쳐 한 시간에 이만큼만 보냅니다. */
    static final int MAX_MAILS = 5;
    static final int MAIL_WINDOW_MINUTES = 60;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcClient jdbcClient;
    private final MailOutbox mailOutbox;
    private final MemberService memberService;
    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final AttemptCounter mailCounter;

    EmailVerificationService(JdbcClient jdbcClient, MailOutbox mailOutbox, MemberService memberService,
                             MemberRepository memberRepository, PasswordEncoder passwordEncoder) {
        this.jdbcClient = jdbcClient;
        this.mailOutbox = mailOutbox;
        this.memberService = memberService;
        this.memberRepository = memberRepository;
        this.passwordEncoder = passwordEncoder;
        mailCounter = new AttemptCounter(jdbcClient, "mail_request", MAX_MAILS, MAIL_WINDOW_MINUTES);
    }

    private record CodeRow(String email, String codeHash) {
    }

    public boolean isRequired() {
        return mailOutbox.isEnabled();
    }

    /**
     * 가입하려는 이메일로 인증번호를 보냅니다. 입력한 이름과 비밀번호는 저장하지 않고 인증번호와 함께 다시 받습니다.
     * 저장해 두면 남이 같은 이메일로 다시 요청해, 주인이 인증할 때 그 사람의 비밀번호로 가입되게 할 수 있습니다.
     */
    @Transactional
    public void sendSignUpCode(String email) {
        String normalized = MemberService.normalize(email);
        countMail(normalized);
        if (!memberRepository.existsByEmail(normalized)) {
            sendCode(normalized);
            return;
        }
        // 화면에는 똑같이 보냈다고만 하고, 가입된 이메일이라는 것은 메일 주인에게만 알립니다.
        mailOutbox.enqueue(List.of(normalized), "[결] 이미 가입한 이메일입니다", """
                이 이메일로 회원가입을 요청했지만 이미 가입되어 있습니다.

                로그인: %s
                비밀번호 찾기: %s

                직접 요청하지 않았다면 이 메일은 무시해 주세요.
                """.formatted(mailOutbox.link("/login"), mailOutbox.link("/forgot-password")),
                Duration.ofMinutes(CODE_MINUTES));
    }

    /** 틀린 횟수가 남아야 하므로 이 메서드 전체를 트랜잭션으로 묶지 않습니다. */
    @Transactional(propagation = Propagation.NEVER)
    public void signUp(String email, String password, String name, String code) {
        check(email, code);
        memberService.signUpVerified(email, password, name);
        delete(email);
    }

    @Transactional
    public void sendMemberCode(Long memberId) {
        Member member = memberRepository.findById(memberId).orElseThrow();
        if (member.isEmailVerified()) {
            throw ApiException.conflict("이미 인증한 이메일입니다.");
        }
        if (!mailOutbox.isEnabled()) {
            throw mailUnavailable();
        }
        countMail(member.getEmail());
        sendCode(member.getEmail());
    }

    @Transactional(propagation = Propagation.NEVER)
    public void verifyMember(Long memberId, String code) {
        String email = memberRepository.findById(memberId).orElseThrow().getEmail();
        check(email, code);
        memberService.markEmailVerified(memberId);
        delete(email);
    }

    @Transactional(readOnly = true)
    public boolean isVerified(Long memberId) {
        return memberRepository.findById(memberId).orElseThrow().isEmailVerified();
    }

    /** 메일을 요청한 횟수를 셉니다. 가입하지 않은 이메일도 똑같이 세어 가입 여부가 드러나지 않게 합니다. */
    void countMail(String email) {
        mailCounter.add(email, "메일을 여러 번 요청해 잠시 막았습니다.");
    }

    static ApiException mailUnavailable() {
        return ApiException.unavailable("지금은 메일을 보낼 수 없습니다. 관리자에게 문의해 주세요.");
    }

    /** 새로 보내면 이전 인증번호는 쓸 수 없습니다. */
    private void sendCode(String email) {
        String code = "%06d".formatted(RANDOM.nextInt(1_000_000));
        jdbcClient.sql("""
                        insert into email_code (email, code_hash, attempts, expires_at)
                        values (:email, :hash, 0, utc_timestamp(6) + interval :minutes minute) as new
                        on duplicate key update email = new.email, code_hash = new.code_hash, attempts = 0,
                            expires_at = new.expires_at""")
                .param("email", email).param("hash", passwordEncoder.encode(code)).param("minutes", CODE_MINUTES)
                .update();
        // 제목은 관리자의 메일 화면에 보이므로 인증번호는 본문에만 씁니다.
        mailOutbox.enqueue(List.of(email), "[결] 이메일 인증번호입니다", """
                인증번호: %s

                화면에 %d분 안에 입력해 주세요.
                직접 요청하지 않았다면 이 메일은 무시해 주세요. 다른 사람에게 번호를 알려 주지 마세요.
                """.formatted(code, CODE_MINUTES), Duration.ofMinutes(CODE_MINUTES));
    }

    /** 확인하기 전에 횟수를 먼저 세어, 한꺼번에 여러 번호를 보내도 정한 횟수까지만 확인합니다. */
    private void check(String email, String code) {
        String normalized = MemberService.normalize(email);
        int counted = jdbcClient.sql("""
                        update email_code set attempts = attempts + 1
                        where email = :email and attempts < :max and expires_at > utc_timestamp(6)""")
                .param("email", normalized).param("max", MAX_WRONG).update();
        if (counted == 0) {
            throw ApiException.badRequest("인증번호의 시간이 지났거나 여러 번 틀렸습니다. 인증번호를 다시 받아 주세요.");
        }
        // 콜레이션이 같게 보는 다른 주소("é"와 "e")로 받은 인증번호로는 인증할 수 없습니다.
        boolean matches = jdbcClient.sql("select email, code_hash from email_code where email = :email")
                .param("email", normalized).query(CodeRow.class).optional()
                .filter(row -> row.email().equals(normalized) && passwordEncoder.matches(code, row.codeHash()))
                .isPresent();
        if (!matches) {
            throw ApiException.badRequest("인증번호가 올바르지 않습니다.");
        }
    }

    private void delete(String email) {
        jdbcClient.sql("delete from email_code where email = :email")
                .param("email", MemberService.normalize(email)).update();
    }

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    void deleteExpired() {
        mailCounter.deleteExpired();
        jdbcClient.sql("delete from email_code where expires_at <= utc_timestamp(6)").update();
    }
}
