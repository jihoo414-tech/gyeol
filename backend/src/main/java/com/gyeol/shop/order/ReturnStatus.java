package com.gyeol.shop.order;

public enum ReturnStatus {
    /** 구매자가 신청하고 관리자가 확인하기 전 */
    REQUESTED,
    /** 상품을 돌려받아 환불한 상태 */
    COMPLETED,
    /** 관리자가 거절한 상태. 기간 안이면 다시 신청할 수 있습니다. */
    REJECTED
}
