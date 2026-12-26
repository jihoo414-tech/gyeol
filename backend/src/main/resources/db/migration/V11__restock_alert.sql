-- 품절된 사이즈의 재입고 알림 신청입니다. 재고가 들어오면 restocked_at을 채우고, 그때부터 알림으로 보여 줍니다.
CREATE TABLE `restock_alert` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `member_id` bigint NOT NULL,
  `option_id` bigint NOT NULL,
  `restocked_at` datetime(6) DEFAULT NULL,
  `is_read` bit(1) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_restock_alert_member_option` (`member_id`,`option_id`),
  KEY `idx_restock_alert_option` (`option_id`,`restocked_at`),
  CONSTRAINT `fk_restock_alert_member` FOREIGN KEY (`member_id`) REFERENCES `member` (`id`),
  CONSTRAINT `fk_restock_alert_option` FOREIGN KEY (`option_id`) REFERENCES `product_option` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
