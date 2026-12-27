package com.gyeol.shop.member;

import com.gyeol.shop.common.ApiException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class MemberService implements UserDetailsService {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;

    /** BCrypt가 72바이트까지만 받습니다. 한글은 한 글자가 3바이트입니다. */
    private static final int MAX_PASSWORD_BYTES = 72;

    public static boolean isPasswordTooLong(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
    }

    static void checkPassword(String password) {
        if (isPasswordTooLong(password)) {
            throw ApiException.badRequest("비밀번호가 너무 깁니다. 한글로만 쓰면 24자까지 쓸 수 있습니다.");
        }
    }

    /** 이메일을 확인하지 않고 가입시킵니다. 메일을 보낼 수 없는 서버에서만 씁니다. */
    public void signUp(String email, String password, String name) {
        signUp(email, password, name, false);
    }

    void signUpVerified(String email, String password, String name) {
        signUp(email, password, name, true);
    }

    private void signUp(String email, String password, String name, boolean verified) {
        checkPassword(password);
        String normalized = normalize(email);
        if (memberRepository.existsByEmail(normalized)) {
            throw duplicateEmail();
        }
        Member member = new Member(normalized, passwordEncoder.encode(password), name.strip());
        if (verified) {
            member.verifyEmail();
        }
        try {
            memberRepository.saveAndFlush(member);
        } catch (DataIntegrityViolationException e) {
            // 같은 이메일로 동시에 가입한 경우 유니크 제약이 막아 줍니다.
            throw duplicateEmail();
        }
    }

    @Transactional
    void markEmailVerified(Long memberId) {
        memberRepository.findForUpdate(memberId).orElseThrow().verifyEmail();
    }

    /** 메일로 받은 링크를 확인한 뒤에 부릅니다. 회원의 이메일을 돌려줍니다. */
    @Transactional
    String resetPassword(Long memberId, String password) {
        checkPassword(password);
        Member member = memberRepository.findForUpdate(memberId).orElseThrow();
        member.changePassword(passwordEncoder.encode(password));
        member.verifyEmail();
        return member.getEmail();
    }

    /** 이미 가입된 이메일은 관리자로 올리지 않습니다. 이메일을 인증하지 않은 회원도 있어 본인인지 알 수 없기 때문입니다. */
    public void createAdmin(String email, String password) {
        String normalized = normalize(email);
        var existing = memberRepository.findByEmail(normalized);
        if (existing.isEmpty()) {
            memberRepository.save(Member.admin(normalized, passwordEncoder.encode(password)));
        } else if (existing.get().getRole() != Role.ADMIN) {
            log.warn("ADMIN_EMAIL이 이미 일반 회원으로 가입되어 있어 관리자 계정을 만들지 않았습니다. 다른 이메일을 쓰세요.");
        }
    }

    @Override
    public LoginMember loadUserByUsername(String email) {
        return memberRepository.findByEmail(normalize(email))
                .map(LoginMember::new)
                .orElseThrow(() -> new UsernameNotFoundException("member not found"));
    }

    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static ApiException duplicateEmail() {
        return ApiException.conflict("이미 가입된 이메일입니다.");
    }
}
