package com.gyeol.shop.payment;

import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.payment.RefundService.RefundResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** /api/admin 아래는 SecurityConfig에서 관리자만 허용합니다. */
@RestController
@RequestMapping("/api/admin/refunds")
@RequiredArgsConstructor
public class AdminRefundController {

    private final RefundService refundService;

    @GetMapping
    public PageResponse<RefundResponse> list(@RequestParam(required = false) RefundStatus status,
                                             @RequestParam(defaultValue = "0") int page) {
        return refundService.list(status, page);
    }

    @PostMapping("/{id}/retry")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retry(@PathVariable Long id) {
        refundService.retry(id);
    }
}
