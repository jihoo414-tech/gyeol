-- 상품마다 하나씩 정하는 타임세일입니다. 정한 적이 없으면 모두 NULL이고, 끝난 세일은 새로 정할 때까지 남습니다.
-- 시작과 끝에 맞춰 값을 바꾸는 작업은 없습니다. 읽을 때마다 지금 시각과 비교해 sale_price와 time_sale_price 가운데 하나를 고릅니다.
ALTER TABLE `product`
  ADD COLUMN `time_sale_rate` int DEFAULT NULL,
  ADD COLUMN `time_sale_price` int DEFAULT NULL,
  ADD COLUMN `time_sale_starts_at` datetime(6) DEFAULT NULL,
  ADD COLUMN `time_sale_ends_at` datetime(6) DEFAULT NULL;
