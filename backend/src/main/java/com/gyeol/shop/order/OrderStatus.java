package com.gyeol.shop.order;

import java.util.Set;

/**
 * 카드로 결제하면 PAYMENT_PENDING에서 시작해 PAID나 PAYMENT_FAILED가 됩니다. 그 뒤로는
 * PAID → PREPARING → SHIPPING → DELIVERED 순서로만 바뀌고, 배송을 시작하기 전까지 취소할 수 있습니다.
 */
public enum OrderStatus {
    /** 결제 승인을 기다리는 중. 재고, 쿠폰, 적립금은 이미 잡아 둔 상태 */
    PAYMENT_PENDING,
    /** 결제가 승인되지 않음. 재고, 쿠폰, 적립금을 되돌린 상태 */
    PAYMENT_FAILED,
    /** 결제 완료 */
    PAID,
    /** 배송 준비 중 */
    PREPARING,
    /** 배송 중 */
    SHIPPING,
    /** 배송 완료 */
    DELIVERED,
    /** 주문 취소. 재고, 쿠폰, 적립금을 되돌린 상태 */
    CANCELED;

    /** 산 것으로 치지 않는 상태 */
    public static final Set<OrderStatus> NOT_BOUGHT = Set.of(PAYMENT_PENDING, PAYMENT_FAILED, CANCELED);

    boolean canCancel() {
        return this == PAID || this == PREPARING;
    }

    boolean canChangeTo(OrderStatus next) {
        return switch (this) {
            case PAID -> next == PREPARING;
            case PREPARING -> next == SHIPPING;
            case SHIPPING -> next == DELIVERED;
            case PAYMENT_PENDING, PAYMENT_FAILED, DELIVERED, CANCELED -> false;
        };
    }
}
