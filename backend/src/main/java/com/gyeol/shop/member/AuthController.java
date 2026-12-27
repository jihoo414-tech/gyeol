package com.gyeol.shop.member;

import com.gyeol.shop.member.ManagedBrandReader.ManagedBrand;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final MemberService memberService;
    private final LoginAttemptService loginAttemptService;
    private final ManagedBrandReader managedBrandReader;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository contextRepository;

    public record SignUpRequest(
            @NotBlank(message = "이메일을 입력해 주세요.")
            @Email(message = "이메일 형식이 올바르지 않습니다.")
            @Size(max = 190, message = "이메일이 너무 깁니다.") String email,
            @NotBlank(message = "비밀번호를 입력해 주세요.")
            @Size(min = 8, max = 64, message = "비밀번호는 8~64자로 입력해 주세요.") String password,
            @NotBlank(message = "이름을 입력해 주세요.")
            @Size(max = 30, message = "이름은 30자 이하로 입력해 주세요.") String name) {
    }

    public record LoginRequest(
            @NotBlank(message = "이메일을 입력해 주세요.")
            @Size(max = 190, message = "이메일이 너무 깁니다.") String email,
            @NotBlank(message = "비밀번호를 입력해 주세요.") String password) {
    }

    /** brand는 이 회원이 맡은 브랜드이고, 브랜드 담당자가 아니면 null입니다. */
    public record MemberResponse(Long id, String email, String name, Role role, ManagedBrand brand) {
    }

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public void signUp(@Valid @RequestBody SignUpRequest request) {
        memberService.signUp(request.email(), request.password(), request.name());
    }

    @PostMapping("/login")
    public MemberResponse login(@Valid @RequestBody LoginRequest body,
                                HttpServletRequest request, HttpServletResponse response) {
        loginAttemptService.start(body.email());
        var authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(body.email(), body.password()));
        loginAttemptService.clear(body.email());
        // 세션 고정 공격을 막기 위해 로그인할 때 세션 ID를 바꿉니다.
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
        return toResponse((LoginMember) authentication.getPrincipal());
    }

    /** 비로그인 상태면 204를 돌려줍니다. */
    @GetMapping("/me")
    public ResponseEntity<MemberResponse> me(@AuthenticationPrincipal LoginMember member) {
        return member == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(toResponse(member));
    }

    private MemberResponse toResponse(LoginMember member) {
        return new MemberResponse(member.getId(), member.getUsername(), member.getName(), member.getRole(),
                managedBrandReader.managedBrand(member.getId()).orElse(null));
    }
}
