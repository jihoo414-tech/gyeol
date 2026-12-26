package com.gyeol.shop.member;

import com.gyeol.shop.common.ApiException;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MemberService implements UserDetailsService {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;

    public void signUp(String email, String password, String name) {
        String normalized = normalize(email);
        if (memberRepository.existsByEmail(normalized)) {
            throw duplicateEmail();
        }
        try {
            memberRepository.saveAndFlush(new Member(normalized, passwordEncoder.encode(password), name.strip()));
        } catch (DataIntegrityViolationException e) {
            // 같은 이메일로 동시에 가입한 경우 유니크 제약이 막아 줍니다.
            throw duplicateEmail();
        }
    }

    @Override
    public LoginMember loadUserByUsername(String email) {
        return memberRepository.findByEmail(normalize(email))
                .map(LoginMember::new)
                .orElseThrow(() -> new UsernameNotFoundException("member not found"));
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static ApiException duplicateEmail() {
        return ApiException.conflict("이미 가입된 이메일입니다.");
    }
}
