package com.gyeol.shop.sales;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** /api/admin 아래는 SecurityConfig에서 관리자만 허용합니다. */
@RestController
@RequestMapping("/api/admin/sales")
@RequiredArgsConstructor
public class AdminSalesController {

    private final SalesService salesService;

    @GetMapping
    public SalesService.SalesReport report(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return salesService.report(from, to, null);
    }

    /** 기간과 관계없이 지금 재고입니다. */
    @GetMapping("/stock")
    public SalesService.StockReport stock() {
        return salesService.stock(null);
    }
}
