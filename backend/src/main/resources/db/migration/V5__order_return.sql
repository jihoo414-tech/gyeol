-- 배송이 끝난 상품의 반품 신청을 저장합니다.
ALTER TABLE `orders`
  ADD COLUMN `delivered_at` datetime(6) DEFAULT NULL;

-- 이전 주문은 배송이 끝난 시각을 알 수 없으므로, 지금 끝난 것으로 보고 반품 기간을 줍니다.
UPDATE `orders` SET `delivered_at` = UTC_TIMESTAMP(6) WHERE `status` = 'DELIVERED';

ALTER TABLE `order_item`
  ADD COLUMN `returned_quantity` int NOT NULL DEFAULT 0;

CREATE TABLE `order_return` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_item_id` bigint NOT NULL,
  `quantity` int NOT NULL,
  `reason` enum('CHANGE_OF_MIND','DEFECT','SIZE','WRONG_ITEM') NOT NULL,
  `detail` varchar(500) DEFAULT NULL,
  `status` enum('COMPLETED','REJECTED','REQUESTED') NOT NULL,
  `refund_price` bigint NOT NULL,
  `reject_reason` varchar(200) DEFAULT NULL,
  `requested_at` datetime(6) NOT NULL,
  `processed_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_order_return_status` (`status`),
  CONSTRAINT `fk_order_return_order_item` FOREIGN KEY (`order_item_id`) REFERENCES `order_item` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
