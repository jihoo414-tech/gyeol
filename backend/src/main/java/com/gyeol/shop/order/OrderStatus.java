package com.gyeol.shop.order;

/**
 * PAID → PREPARING → SHIPPING → DELIVERED 순서로만 바뀌고, 배송을 시작하기 전까지 취소할 수 있습니다.
 * 적은 순서로 가장 늦은 배송을 찾으므로 바꾸지 마세요.
 */
public enum OrderStatus {
    /** 모의 결제 완료 */
    PAID,
    /** 배송 준비 중 */
    PREPARING,
    /** 배송 중 */
    SHIPPING,
    /** 배송 완료 */
    DELIVERED,
    /** 주문 취소. 재고, 쿠폰, 적립금을 되돌린 상태 */
    CANCELED;

    boolean canCancel() {
        return this == PAID || this == PREPARING;
    }

    boolean canChangeTo(OrderStatus next) {
        return switch (this) {
            case PAID -> next == PREPARING;
            case PREPARING -> next == SHIPPING;
            case SHIPPING -> next == DELIVERED;
            case DELIVERED, CANCELED -> false;
        };
    }
}
