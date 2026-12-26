package com.gyeol.shop.product;

import com.gyeol.shop.restock.RestockAlertRepository;
import java.time.Instant;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 취소나 반품으로 돌아온 재고를 더합니다. 재고를 늘릴 때 재입고 알림이 빠지지 않게 여기로 모읍니다. */
@Service
@RequiredArgsConstructor
public class StockService {

    private final ProductOptionRepository optionRepository;
    private final RestockAlertRepository restockAlertRepository;

    /** quantities는 옵션 id별로 되돌릴 수량입니다. 부르는 쪽 트랜잭션에 묶여 함께 저장되거나 취소됩니다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void restore(Map<Long, Integer> quantities) {
        if (quantities.isEmpty()) {
            return;
        }
        optionRepository.findAllForUpdate(quantities.keySet())
                .forEach(option -> option.increaseStock(quantities.get(option.getId())));
        restockAlertRepository.markRestocked(quantities.keySet(), Instant.now());
    }
}
