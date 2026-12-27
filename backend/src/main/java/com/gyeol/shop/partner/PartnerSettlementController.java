package com.gyeol.shop.partner;

import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.settlement.SettlementService;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/partner/settlements")
@RequiredArgsConstructor
public class PartnerSettlementController {

    private final PartnerService partnerService;
    private final SettlementService settlementService;

    @GetMapping
    public SettlementService.BrandSettlement brand(@AuthenticationPrincipal LoginMember member,
                                                   @RequestParam YearMonth month,
                                                   @RequestParam(defaultValue = "0") int page) {
        return settlementService.brand(partnerService.requireBrand(member.getId()).id(), month, page);
    }
}
