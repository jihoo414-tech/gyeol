package com.gyeol.shop.product;

import java.util.Collection;

/**
 * 재고가 늘거나 판매 상태가 바뀌어 살 수 있게 됐을 수 있는 옵션입니다. 실제로 살 수 있는지는 받는 쪽이 확인합니다.
 * 그사이 들어온 재입고 알림 신청을 놓치지 않게, 옵션 행을 잠근 트랜잭션 안에서 냅니다.
 */
public record OptionsReplenished(Collection<Long> optionIds) {
}
