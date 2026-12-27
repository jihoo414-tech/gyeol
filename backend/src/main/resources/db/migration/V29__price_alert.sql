-- 사이즈마다 거는 희망 가격 알림입니다. 회원이 쿠폰까지 써서 살 수 있는 가격이 target_price 이하가 되면 reached_at을 채웁니다.
CREATE TABLE `price_alert` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `member_id` bigint NOT NULL,
  `option_id` bigint NOT NULL,
  `target_price` int NOT NULL,
  `reached_at` datetime(6) DEFAULT NULL,
  `reached_price` bigint DEFAULT NULL,
  `is_read` bit(1) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_price_alert_member_option` (`member_id`,`option_id`),
  KEY `idx_price_alert_option` (`option_id`),
  KEY `idx_price_alert_reached` (`reached_at`),
  CONSTRAINT `fk_price_alert_member` FOREIGN KEY (`member_id`) REFERENCES `member` (`id`),
  CONSTRAINT `fk_price_alert_option` FOREIGN KEY (`option_id`) REFERENCES `product_option` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
