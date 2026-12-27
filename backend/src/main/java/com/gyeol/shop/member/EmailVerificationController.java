package com.gyeol.shop.member;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** 이메일 인증이 생기기 전에 가입했거나 메일을 쓰지 않는 서버에서 가입한 회원이 나중에 인증합니다. */
@RestController
@RequestMapping("/api/email-verification")
@RequiredArgsConstructor
public class EmailVerificationController {

    private final EmailVerificationService verificationService;

    /** available이 false면 메일을 보낼 수 없는 서버라 인증할 수 없습니다. */
    public record StatusResponse(boolean verified, boolean available) {
    }

    public record CodeRequest(@NotBlank(message = "인증번호를 입력해 주세요.") String code) {
    }

    @GetMapping
    public StatusResponse status(@AuthenticationPrincipal LoginMember member) {
        return new StatusResponse(verificationService.isVerified(member.getId()), verificationService.isRequired());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void send(@AuthenticationPrincipal LoginMember member) {
        verificationService.sendMemberCode(member.getId());
    }

    @PostMapping("/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirm(@AuthenticationPrincipal LoginMember member, @Valid @RequestBody CodeRequest request) {
        verificationService.verifyMember(member.getId(), request.code().strip());
    }
}
