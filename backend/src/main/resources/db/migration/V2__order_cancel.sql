-- 주문 취소 상태와, 취소할 때 되돌릴 쿠폰을 저장합니다.
ALTER TABLE `orders`
  MODIFY COLUMN `status` enum('CANCELED','PAID') NOT NULL,
  ADD COLUMN `member_coupon_id` bigint DEFAULT NULL,
  ADD CONSTRAINT `fk_orders_member_coupon` FOREIGN KEY (`member_coupon_id`) REFERENCES `member_coupon` (`id`);

-- 이전 주문은 쿠폰 이름만 남아 있으므로, 같은 회원이 쓴 같은 이름의 쿠폰을 찾아 연결합니다.
UPDATE `orders` o
  JOIN `member_coupon` mc ON mc.`member_id` = o.`member_id` AND mc.`used_at` IS NOT NULL
  JOIN `coupon` c ON c.`id` = mc.`coupon_id` AND c.`name` = o.`coupon_name`
SET o.`member_coupon_id` = mc.`id`;
