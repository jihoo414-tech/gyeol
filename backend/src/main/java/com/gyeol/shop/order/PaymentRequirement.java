package com.gyeol.shop.order;

/** 주문하려면 결제가 필요한 서버인지. 결제 모듈이 주문을 쓰므로, 주문은 결제 모듈 대신 이것을 써야 순환하지 않습니다. */
public interface PaymentRequirement {

    boolean isRequired();
}
