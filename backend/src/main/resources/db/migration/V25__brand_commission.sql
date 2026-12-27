-- 브랜드별 판매 수수료율(%). 주문할 때의 수수료율을 배송에 남겨서, 나중에 바꿔도 지난 주문의 정산은 그대로입니다.
-- 이전 주문에는 기본 수수료율을 적용합니다.
ALTER TABLE `brand`
  ADD COLUMN `commission_rate` int NOT NULL DEFAULT 20;

ALTER TABLE `shipment`
  ADD COLUMN `commission_rate` int NOT NULL DEFAULT 20,
  ADD INDEX `idx_shipment_delivered_at` (`delivered_at`);

-- 한 달 동안 처리한 반품을 정산에서 찾을 때 씁니다.
ALTER TABLE `order_return`
  ADD INDEX `idx_order_return_processed_at` (`processed_at`);
