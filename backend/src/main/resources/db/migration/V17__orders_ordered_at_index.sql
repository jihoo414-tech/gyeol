-- 매출 현황과 랭킹에서 기간으로 주문을 찾을 때 씁니다.
ALTER TABLE `orders`
  ADD INDEX `idx_orders_ordered_at` (`ordered_at`);
