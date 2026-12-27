package com.gyeol.shop.settlement;

import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** /api/admin 아래는 SecurityConfig에서 관리자만 허용합니다. */
@RestController
@RequestMapping("/api/admin/settlements")
@RequiredArgsConstructor
public class AdminSettlementController {

    private final SettlementService settlementService;

    @GetMapping
    public SettlementService.MonthlySettlement month(@RequestParam YearMonth month) {
        return settlementService.month(month);
    }

    @GetMapping("/{brandId}")
    public SettlementService.BrandSettlement brand(@PathVariable Long brandId, @RequestParam YearMonth month,
                                                   @RequestParam(defaultValue = "0") int page) {
        return settlementService.brand(brandId, month, page);
    }
}
