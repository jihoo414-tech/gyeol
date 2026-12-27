package com.gyeol.shop.pricealert;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 기다리는 희망 가격을 정해진 간격으로 다시 계산합니다.
 * 회원의 구매가는 상품 가격뿐 아니라 쿠폰 발행과 소진, 만료, 주문 취소로 돌아온 쿠폰, 등급, 발매 시각에 따라서도 바뀝니다.
 * 바뀌는 곳마다 이벤트를 내면 하나만 빠져도 알림이 오지 않고, 시간이 지나 바뀌는 것은 이벤트로 알 수도 없습니다.
 * 서버가 여러 대여도 먼저 바꾼 서버만 알리므로 겹치지 않습니다.
 */
@Component
@RequiredArgsConstructor
class PriceAlertChecker {

    private static final int CHUNK_SIZE = 500;

    private final PriceAlertService alertService;

    @Scheduled(fixedDelayString = "${app.price-alert.check-interval}")
    void check() {
        var memberIds = alertService.findMembersToCheck();
        for (int from = 0; from < memberIds.size(); from += CHUNK_SIZE) {
            alertService.notifyReached(memberIds.subList(from, Math.min(from + CHUNK_SIZE, memberIds.size())));
        }
    }
}
