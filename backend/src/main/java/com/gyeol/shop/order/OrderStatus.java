package com.gyeol.shop.order;

public enum OrderStatus {
    /** 모의 결제 완료 */
    PAID,
    /** 주문 취소. 재고와 쿠폰을 되돌린 상태 */
    CANCELED
}
