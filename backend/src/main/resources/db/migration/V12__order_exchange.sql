-- 반품 신청에 교환을 더합니다. 바꿀 사이즈가 있으면 교환이고, 이전 신청은 모두 반품입니다.
ALTER TABLE `order_return`
  ADD COLUMN `exchange_size` varchar(20) DEFAULT NULL;
