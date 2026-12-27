package com.gyeol.shop.partner;

import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.ManagedBrandReader.ManagedBrand;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** 초대받은 회원이 아직 담당자가 아닐 때 쓰므로, 로그인만 했으면 됩니다. */
@RestController
@RequestMapping("/api/partner/invites")
@RequiredArgsConstructor
public class PartnerInviteController {

    private final PartnerService partnerService;

    @GetMapping("/{code}")
    public ManagedBrand get(@PathVariable String code) {
        return partnerService.invitedBrand(code);
    }

    @PostMapping("/{code}/accept")
    public ManagedBrand accept(@AuthenticationPrincipal LoginMember member, @PathVariable String code) {
        return partnerService.accept(member.getId(), code);
    }
}
