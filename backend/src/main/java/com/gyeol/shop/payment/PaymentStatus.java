package com.gyeol.shop.payment;

public enum PaymentStatus {
    /** 결제창을 연 상태. 아직 주문도 없고 돈도 움직이지 않았습니다. */
    READY,
    /** 재고를 잡고 승인을 요청한 상태. 결과를 받지 못했으면 PaymentReconciler가 확인합니다. */
    CONFIRMING,
    PAID,
    /** 승인되지 않아 주문이 잡아 둔 것을 모두 되돌린 상태 */
    FAILED
}
