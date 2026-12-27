package com.gyeol.shop.payment;

import com.gyeol.shop.order.PaymentRequirement;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 토스페이먼츠 키(TOSS_CLIENT_KEY, TOSS_SECRET_KEY)를 넣지 않으면 결제 없이 모의로 주문합니다.
 * 상품이 가상이라 실제로 돈이 나가는 라이브 키는 받지 않습니다.
 */
@Component
class TossSettings implements PaymentRequirement {

    final boolean enabled;
    final String clientKey;
    final String secretKey;

    TossSettings(@Value("${app.payment.toss.client-key:}") String clientKey,
                 @Value("${app.payment.toss.secret-key:}") String secretKey) {
        this.clientKey = clientKey.strip();
        this.secretKey = secretKey.strip();
        enabled = !this.clientKey.isEmpty() || !this.secretKey.isEmpty();
        // 오류 문구가 로그에 남으므로 키 값은 넣지 않습니다.
        if (enabled && !(this.clientKey.startsWith("test_ck_") && this.secretKey.startsWith("test_sk_"))) {
            throw new IllegalStateException("TOSS_CLIENT_KEY에는 test_ck_로 시작하는 클라이언트 키를, "
                    + "TOSS_SECRET_KEY에는 test_sk_로 시작하는 시크릿 키를 넣어야 합니다. 토스페이먼츠 개발자센터의 "
                    + "'API 개별 연동 키'이고, 둘은 같은 상점의 것이어야 합니다.");
        }
    }

    @Override
    public boolean isRequired() {
        return enabled;
    }
}
