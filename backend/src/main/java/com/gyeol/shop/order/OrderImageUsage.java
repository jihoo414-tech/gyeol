package com.gyeol.shop.order;

import com.gyeol.shop.product.ProductImageUsage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 이미 주문한 고객의 주문 내역에는 사진이 계속 보여야 합니다. */
@Component
@RequiredArgsConstructor
class OrderImageUsage implements ProductImageUsage {

    private final OrderRepository orderRepository;

    @Override
    public boolean isUsed(String imageId) {
        return orderRepository.existsByItemsImageId(imageId);
    }
}
