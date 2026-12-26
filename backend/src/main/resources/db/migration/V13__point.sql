-- 적립금 잔액과 내역을 추가합니다. 이미 있던 주문은 적립하지 않으므로 0으로 둡니다.
ALTER TABLE `member`
  ADD COLUMN `point_balance` bigint NOT NULL DEFAULT 0;

ALTER TABLE `orders`
  ADD COLUMN `used_points` bigint NOT NULL DEFAULT 0,
  ADD COLUMN `reward_points` bigint NOT NULL DEFAULT 0;

ALTER TABLE `order_return`
  ADD COLUMN `refund_points` bigint NOT NULL DEFAULT 0,
  ADD COLUMN `revoked_points` bigint NOT NULL DEFAULT 0;

CREATE TABLE `point_history` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `member_id` bigint NOT NULL,
  `type` enum('ORDER_REFUND','ORDER_REVOKE','ORDER_REWARD','ORDER_USE','REVIEW_REVOKE','REVIEW_REWARD') NOT NULL,
  `amount` bigint NOT NULL,
  `order_id` bigint DEFAULT NULL,
  `product_id` bigint DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_point_history_member_product` (`member_id`,`product_id`),
  CONSTRAINT `fk_point_history_member` FOREIGN KEY (`member_id`) REFERENCES `member` (`id`),
  CONSTRAINT `fk_point_history_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
