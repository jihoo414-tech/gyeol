package com.gyeol.shop.wish;

import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.product.ProductController.ProductSummary;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/wishes")
@RequiredArgsConstructor
public class WishController {

    private final WishService wishService;

    @GetMapping
    public List<ProductSummary> list(@AuthenticationPrincipal LoginMember member) {
        return wishService.list(member.getId());
    }

    /** 머리말의 숫자와 하트 표시처럼 상품 번호만 필요할 때 씁니다. */
    @GetMapping("/ids")
    public List<Long> productIds(@AuthenticationPrincipal LoginMember member) {
        return wishService.productIds(member.getId());
    }

    @PutMapping("/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void add(@AuthenticationPrincipal LoginMember member, @PathVariable Long productId) {
        wishService.add(member.getId(), productId);
    }

    @DeleteMapping("/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal LoginMember member, @PathVariable Long productId) {
        wishService.remove(member.getId(), productId);
    }
}
