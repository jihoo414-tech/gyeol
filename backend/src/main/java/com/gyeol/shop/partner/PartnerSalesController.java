package com.gyeol.shop.partner;

import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.sales.SalesService;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/partner/sales")
@RequiredArgsConstructor
public class PartnerSalesController {

    private final PartnerService partnerService;
    private final SalesService salesService;

    @GetMapping
    public SalesService.SalesReport report(@AuthenticationPrincipal LoginMember member, @RequestParam LocalDate from,
                                           @RequestParam LocalDate to) {
        return salesService.report(from, to, partnerService.requireBrand(member.getId()).id());
    }

    /** 기간과 관계없이 지금 재고입니다. */
    @GetMapping("/stock")
    public SalesService.StockReport stock(@AuthenticationPrincipal LoginMember member) {
        return salesService.stock(partnerService.requireBrand(member.getId()).id());
    }
}
