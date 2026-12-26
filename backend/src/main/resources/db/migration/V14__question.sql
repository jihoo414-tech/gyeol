-- 상품 상세에서 묻고 관리자가 답하는 문의입니다. 답변은 문의마다 하나이고, 아직 없으면 NULL입니다.
CREATE TABLE `question` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `product_id` bigint NOT NULL,
  `member_id` bigint NOT NULL,
  `content` varchar(1000) NOT NULL,
  `secret` bit(1) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `answer` varchar(1000) DEFAULT NULL,
  `answered_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_question_product` (`product_id`),
  KEY `idx_question_member` (`member_id`),
  KEY `idx_question_answered_at` (`answered_at`),
  CONSTRAINT `fk_question_product` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`),
  CONSTRAINT `fk_question_member` FOREIGN KEY (`member_id`) REFERENCES `member` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
