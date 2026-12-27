package com.gyeol.shop.partner;

import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.order.AdminOrderController.StatusRequest;
import com.gyeol.shop.order.AdminReturnController.RejectRequest;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.order.OrderStatus;
import com.gyeol.shop.order.ReturnService;
import com.gyeol.shop.order.ReturnStatus;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** 자기 브랜드가 보낼 배송과 그 상품의 반품, 교환만 다룹니다. */
@RestController
@RequestMapping("/api/partner")
@RequiredArgsConstructor
public class PartnerOrderController {

    private final PartnerService partnerService;
    private final OrderService orderService;
    private final ReturnService returnService;

    @GetMapping("/shipments")
    public PageResponse<OrderService.BrandShipment> shipments(@AuthenticationPrincipal LoginMember member,
                                                              @RequestParam(required = false) OrderStatus status,
                                                              @RequestParam(defaultValue = "0") int page) {
        return orderService.listShipments(brandId(member), status, page);
    }

    @PutMapping("/shipments/{id}/status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeStatus(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                             @Valid @RequestBody StatusRequest request) {
        orderService.requireBrand(id, brandId(member));
        orderService.changeStatus(id, request.status());
    }

    @GetMapping("/returns")
    public PageResponse<ReturnService.AdminReturnResponse> returns(@AuthenticationPrincipal LoginMember member,
                                                                   @RequestParam(required = false) ReturnStatus status,
                                                                   @RequestParam(defaultValue = "0") int page) {
        return returnService.list(brandId(member), status, page);
    }

    @PostMapping("/returns/{id}/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void complete(@AuthenticationPrincipal LoginMember member, @PathVariable Long id) {
        returnService.requireBrand(id, brandId(member));
        returnService.complete(id);
    }

    @PostMapping("/returns/{id}/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reject(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                       @Valid @RequestBody RejectRequest request) {
        returnService.requireBrand(id, brandId(member));
        returnService.reject(id, request.reason());
    }

    private Long brandId(LoginMember member) {
        return partnerService.requireBrand(member.getId()).id();
    }
}
