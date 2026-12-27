package com.gyeol.shop.order;

import java.time.Instant;

/** 주문한 날의 매출 집계가 달라졌습니다. 취소, 배송 완료, 반품 완료를 저장하는 트랜잭션 안에서 냅니다. */
public record OrderSalesChanged(Instant orderedAt) {
}
