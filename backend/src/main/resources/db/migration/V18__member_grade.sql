-- 이 등급 이상인 회원만 받을 수 있는 쿠폰을 만듭니다. BRONZE면 모든 회원이 받습니다.
-- 회원의 등급은 주문에서 바로 계산하므로 저장하지 않습니다.
ALTER TABLE `coupon`
  ADD COLUMN `min_grade` enum('BRONZE','GOLD','PLATINUM','SILVER') NOT NULL DEFAULT 'BRONZE';
