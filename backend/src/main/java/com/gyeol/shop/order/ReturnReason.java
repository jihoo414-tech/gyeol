package com.gyeol.shop.order;

public enum ReturnReason {
    /** 단순 변심 */
    CHANGE_OF_MIND,
    /** 사이즈가 맞지 않음 */
    SIZE,
    /** 상품 불량 */
    DEFECT,
    /** 다른 상품이 배송됨 */
    WRONG_ITEM;

    /** 불량이거나 다른 상품이면 주문한 옵션의 재고로 바로 되돌리지 않습니다. */
    boolean restocks() {
        return this == CHANGE_OF_MIND || this == SIZE;
    }
}
