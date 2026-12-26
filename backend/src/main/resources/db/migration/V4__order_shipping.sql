-- 배송 단계를 추가하고, 관리자 화면에서 상태별로 찾을 때 쓸 인덱스를 만듭니다.
ALTER TABLE `orders`
  MODIFY COLUMN `status` enum('CANCELED','DELIVERED','PAID','PREPARING','SHIPPING') NOT NULL,
  ADD INDEX `idx_orders_status` (`status`);
