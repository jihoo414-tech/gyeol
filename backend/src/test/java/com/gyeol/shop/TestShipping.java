package com.gyeol.shop;

import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.order.OrderStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;

/** 브랜드마다 나뉜 배송을 주문 하나로 묶어 한꺼번에 다음 단계로 넘깁니다. */
@RequiredArgsConstructor
class TestShipping {

    private final OrderService orderService;
    private final JdbcTemplate jdbc;

    void changeStatus(Long orderId, OrderStatus next) {
        jdbc.queryForList("select id from shipment where order_id = ? order by id", Long.class, orderId)
                .forEach(id -> orderService.changeStatus(id, next));
    }
}
