package com.gyeol.shop.order;

/** 결제한 돈을 돌려줘야 합니다. amount는 1원 이상이고, 주문 취소나 반품 완료를 저장하는 트랜잭션 안에서 냅니다. */
public record OrderRefunded(Long orderId, long amount, String reason) {
}
