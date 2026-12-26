package com.gyeol.shop.order;

import com.gyeol.shop.common.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** /api/admin 아래는 SecurityConfig에서 관리자만 허용합니다. */
@RestController
@RequestMapping("/api/admin/orders")
@RequiredArgsConstructor
public class AdminOrderController {

    private final OrderService orderService;

    /** 다음 상태를 직접 받습니다. 버튼을 두 번 눌러도 두 단계를 건너뛰지 않습니다. */
    public record StatusRequest(@NotNull(message = "바꿀 상태를 선택해 주세요.") OrderStatus status) {
    }

    @GetMapping
    public PageResponse<OrderService.OrderResponse> list(@RequestParam(required = false) OrderStatus status,
                                                         @RequestParam(defaultValue = "0") int page) {
        return orderService.listAll(status, page);
    }

    @PutMapping("/{id}/status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        orderService.changeStatus(id, request.status());
    }
}
