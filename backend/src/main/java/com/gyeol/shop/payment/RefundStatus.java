package com.gyeol.shop.payment;

public enum RefundStatus {
    /** 환불을 기다리거나 다시 시도하는 중 */
    PENDING,
    DONE,
    /** 다시 시도해도 소용없거나 횟수를 다 쓴 상태. 관리자가 다시 시도할 수 있습니다. */
    FAILED
}
