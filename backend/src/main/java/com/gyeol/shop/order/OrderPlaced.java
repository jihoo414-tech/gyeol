package com.gyeol.shop.order;

/** 주문하고 결제까지 마쳤습니다. paidPrice는 쿠폰과 적립금을 뺀 결제 금액입니다. */
public record OrderPlaced(Long orderId, long paidPrice) {
}
