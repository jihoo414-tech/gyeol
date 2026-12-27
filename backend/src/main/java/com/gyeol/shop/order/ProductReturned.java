package com.gyeol.shop.order;

/** 상품 반품이 완료됐습니다. 교환은 해당하지 않습니다. 반품을 완료하는 트랜잭션 안에서 냅니다. */
public record ProductReturned(Long memberId, Long productId) {
}
