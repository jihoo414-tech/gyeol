-- 관리자 권한과 상품 판매 중지를 추가합니다.
ALTER TABLE `member`
  ADD COLUMN `role` enum('ADMIN','USER') NOT NULL DEFAULT 'USER';

ALTER TABLE `product`
  ADD COLUMN `on_sale` bit(1) NOT NULL DEFAULT b'1';
