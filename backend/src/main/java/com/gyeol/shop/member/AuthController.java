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
    private final EmailVerificationService verificationService;
    private final PasswordResetService passwordResetService;
    private final LoginAttemptService loginAttemptService;
    private final ManagedBrandReader managedBrandReader;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository contextRepository;

    /** code는 처음에는 비워 보내고, 메일로 받은 뒤에 같은 내용과 함께 보냅니다. */
    public record SignUpRequest(
            @NotBlank(message = "이메일을 입력해 주세요.")
            @Email(message = "이메일 형식이 올바르지 않습니다.")
            @Size(max = 190, message = "이메일이 너무 깁니다.") String email,
            @NotBlank(message = "비밀번호를 입력해 주세요.")
            @Size(min = 8, max = 64, message = "비밀번호는 8~64자로 입력해 주세요.") String password,
            @NotBlank(message = "이름을 입력해 주세요.")
            @Size(max = 30, message = "이름은 30자 이하로 입력해 주세요.") String name,
            String code) {
    }

    /** codeSent가 true면 아직 가입되지 않았고, 메일로 보낸 인증번호가 필요합니다. */
    public record SignUpResponse(boolean codeSent) {
    }

    public record PasswordResetRequest(
            @NotBlank(message = "이메일을 입력해 주세요.")
            @Email(message = "이메일 형식이 올바르지 않습니다.")
            @Size(max = 190, message = "이메일이 너무 깁니다.") String email) {
    }

    public record NewPasswordRequest(
            @NotBlank(message = "메일로 받은 링크로 들어와 주세요.") String token,
            @NotBlank(message = "비밀번호를 입력해 주세요.")
            @Size(min = 8, max = 64, message = "비밀번호는 8~64자로 입력해 주세요.") String password) {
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
    public ResponseEntity<SignUpResponse> signUp(@Valid @RequestBody SignUpRequest request) {
        if (!verificationService.isRequired()) {
            memberService.signUp(request.email(), request.password(), request.name());
        } else if (request.code() == null || request.code().isBlank()) {
            // 인증번호를 받은 뒤에야 비밀번호를 고치게 되지 않도록 먼저 확인합니다.
            MemberService.checkPassword(request.password());
            verificationService.sendSignUpCode(request.email());
            return ResponseEntity.accepted().body(new SignUpResponse(true));
        } else {
            verificationService.signUp(request.email(), request.password(), request.name(), request.code().strip());
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(new SignUpResponse(false));
    }

    @PostMapping("/password-reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void requestPasswordReset(@Valid @RequestBody PasswordResetRequest request) {
        passwordResetService.request(request.email());
    }

    @PostMapping("/password-reset/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody NewPasswordRequest request) {
        passwordResetService.reset(request.token(), request.password());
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
