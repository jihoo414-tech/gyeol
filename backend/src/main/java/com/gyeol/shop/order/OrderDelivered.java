package com.gyeol.shop.order;

import java.util.List;

/** 주문에서 한 브랜드의 배송이 끝났습니다. 배송 완료를 저장하는 트랜잭션 안에서 냅니다. productIds에는 같은 상품이 한 번만 들어갑니다. */
public record OrderDelivered(Long memberId, List<Long> productIds) {
}
