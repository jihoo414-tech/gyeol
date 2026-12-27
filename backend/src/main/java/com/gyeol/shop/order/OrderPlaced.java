package com.gyeol.shop.order;

/** 주문을 저장했습니다. paidPrice는 쿠폰과 적립금을 뺀 결제 금액입니다. */
public record OrderPlaced(Long orderId, long paidPrice) {
}
