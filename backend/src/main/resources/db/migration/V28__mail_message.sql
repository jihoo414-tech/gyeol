-- 보낼 메일을 업무 데이터와 같은 트랜잭션에서 저장해 두고, 커밋된 뒤에 따로 보냅니다.
-- next_attempt_at은 다음에 보낼 시각입니다. 보내는 동안에는 몇 분 뒤로 미뤄 다른 서버가 집어 가지 않게 합니다.
CREATE TABLE `mail_message` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `recipient` varchar(190) NOT NULL,
  `subject` varchar(255) NOT NULL,
  `body` varchar(2000) NOT NULL,
  `status` varchar(20) NOT NULL,
  `attempts` int NOT NULL,
  `next_attempt_at` datetime(6) NOT NULL,
  `last_error` varchar(500) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `sent_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_mail_message_due` (`status`,`next_attempt_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
