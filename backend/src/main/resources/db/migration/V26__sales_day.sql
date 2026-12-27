-- 매출 현황이 긴 기간의 주문을 매번 읽지 않도록 지난 날의 합계를 저장합니다. 매출 현황을 열 때 없거나 낡은 날만 채웁니다.
-- stale이 1이면 그 날의 주문이 바뀌어 다시 세야 합니다.
CREATE TABLE `sales_day` (
  `day` date NOT NULL COMMENT '주문한 한국 날짜',
  `stale` bit(1) NOT NULL DEFAULT b'1',
  `order_count` bigint NOT NULL DEFAULT 0,
  `paid` bigint NOT NULL DEFAULT 0,
  `coupon_discount` bigint NOT NULL DEFAULT 0,
  `used_points` bigint NOT NULL DEFAULT 0,
  `canceled_count` bigint NOT NULL DEFAULT 0,
  `canceled_paid` bigint NOT NULL DEFAULT 0,
  `refunded` bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (`day`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sales_day_product` (
  `day` date NOT NULL,
  `product_id` bigint NOT NULL,
  `sold` bigint NOT NULL,
  `returned` bigint NOT NULL,
  `amount` bigint NOT NULL,
  `delivered` bigint NOT NULL,
  PRIMARY KEY (`day`, `product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
