package com.gyeol.shop.point;

public enum PointType {
    /** 배송이 끝난 주문의 적립 */
    ORDER_REWARD,
    /** 반품한 만큼 구매 적립을 되돌림 */
    ORDER_REVOKE,
    /** 주문할 때 사용 */
    ORDER_USE,
    /** 취소하거나 반품해서 쓴 적립금을 돌려받음 */
    ORDER_REFUND,
    /** 리뷰 작성 적립 */
    REVIEW_REWARD,
    /** 리뷰를 지우거나 상품을 모두 반품해서 리뷰 적립을 되돌림 */
    REVIEW_REVOKE
}
