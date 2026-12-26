-- 한정 발매 상품의 판매 시작 시각과 한 사람당 구매 수량입니다. 일반 상품은 둘 다 NULL입니다.
ALTER TABLE `product`
  ADD COLUMN `release_opens_at` datetime(6) DEFAULT NULL,
  ADD COLUMN `release_limit` int DEFAULT NULL;
