-- 토스페이먼츠 결제. 결제창을 열 때 한 줄이 생기고, 돌아와서 승인을 요청할 때 주문(order_id)과 이어집니다.
-- order_uid는 토스에 보내는 주문 번호이자 승인 요청의 멱등키입니다.
-- checkout은 결제창에서 돌아온 뒤 주문할 때 쓸 주문서입니다. 받는 분과 주소가 들어 있어 결제가 끝나면 비웁니다.
-- next_attempt_at은 결과를 다시 확인할 시각입니다. 확인하는 동안에는 1분 뒤로 미뤄 다른 서버가 집어 가지 않게 합니다.
CREATE TABLE `payment` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_uid` varchar(64) NOT NULL,
  `member_id` bigint NOT NULL,
  `amount` bigint NOT NULL,
  `status` varchar(20) NOT NULL,
  `checkout` varchar(4000) DEFAULT NULL,
  `order_id` bigint DEFAULT NULL,
  `payment_key` varchar(200) DEFAULT NULL,
  `method` varchar(50) DEFAULT NULL,
  `attempts` int NOT NULL,
  `next_attempt_at` datetime(6) DEFAULT NULL,
  `last_error` varchar(500) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `confirming_at` datetime(6) DEFAULT NULL,
  `finished_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_payment_order_uid` (`order_uid`),
  UNIQUE KEY `uk_payment_order_id` (`order_id`),
  KEY `idx_payment_due` (`status`,`next_attempt_at`),
  CONSTRAINT `fk_payment_member` FOREIGN KEY (`member_id`) REFERENCES `member` (`id`),
  CONSTRAINT `fk_payment_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 돌려줄 돈. 주문 취소나 반품 완료와 같은 트랜잭션에서 저장하고, 커밋된 뒤에 토스에 취소를 요청합니다.
CREATE TABLE `payment_refund` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `payment_id` bigint NOT NULL,
  `amount` bigint NOT NULL,
  `reason` varchar(200) NOT NULL,
  `status` varchar(20) NOT NULL,
  `idempotency_key` varchar(64) NOT NULL,
  `attempts` int NOT NULL,
  `next_attempt_at` datetime(6) NOT NULL,
  `last_error` varchar(500) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `finished_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_payment_refund_due` (`status`,`next_attempt_at`),
  KEY `idx_payment_refund_payment` (`payment_id`,`status`),
  CONSTRAINT `fk_payment_refund_payment` FOREIGN KEY (`payment_id`) REFERENCES `payment` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 승인을 기다리는 주문과 승인되지 않은 주문. 뒤에 붙이면 이미 있는 주문을 다시 쓰지 않습니다.
ALTER TABLE `orders`
  MODIFY COLUMN `status` enum('CANCELED','DELIVERED','PAID','PREPARING','SHIPPING','PAYMENT_PENDING','PAYMENT_FAILED') NOT NULL;
ALTER TABLE `shipment`
  MODIFY COLUMN `status` enum('CANCELED','DELIVERED','PAID','PREPARING','SHIPPING','PAYMENT_PENDING','PAYMENT_FAILED') NOT NULL;
