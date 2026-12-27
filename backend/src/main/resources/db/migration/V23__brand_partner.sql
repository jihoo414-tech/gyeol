-- 주문을 브랜드별 배송으로 나누고, 브랜드 담당자를 추가합니다.
CREATE TABLE `shipment` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_id` bigint NOT NULL,
  `brand_id` bigint NOT NULL,
  `status` enum('CANCELED','DELIVERED','PAID','PREPARING','SHIPPING') NOT NULL,
  `delivered_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shipment_order_brand` (`order_id`,`brand_id`),
  KEY `idx_shipment_brand_status` (`brand_id`,`status`),
  CONSTRAINT `fk_shipment_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`),
  CONSTRAINT `fk_shipment_brand` FOREIGN KEY (`brand_id`) REFERENCES `brand` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE `order_item`
  ADD COLUMN `shipment_id` bigint DEFAULT NULL;

-- 이전 주문은 주문할 때의 브랜드 이름으로 나누고, 배송 상태는 주문의 상태를 그대로 물려받습니다.
-- 이름이 맞는 브랜드가 없으면 상품의 지금 브랜드로 봅니다.
INSERT INTO `shipment` (`order_id`, `brand_id`, `status`, `delivered_at`)
SELECT DISTINCT o.`id`, COALESCE(b.`id`, p.`brand_id`), o.`status`, o.`delivered_at`
FROM `order_item` i
  JOIN `orders` o ON o.`id` = i.`order_id`
  LEFT JOIN `brand` b ON b.`name` = i.`brand_name`
  LEFT JOIN `product` p ON p.`id` = i.`product_id`
ORDER BY o.`id`;

UPDATE `order_item` i
  LEFT JOIN `brand` b ON b.`name` = i.`brand_name`
  LEFT JOIN `product` p ON p.`id` = i.`product_id`
  JOIN `shipment` s ON s.`order_id` = i.`order_id` AND s.`brand_id` = COALESCE(b.`id`, p.`brand_id`)
SET i.`shipment_id` = s.`id`;

ALTER TABLE `order_item`
  MODIFY COLUMN `shipment_id` bigint NOT NULL,
  ADD CONSTRAINT `fk_order_item_shipment` FOREIGN KEY (`shipment_id`) REFERENCES `shipment` (`id`);

-- 한 회원은 한 브랜드만 맡고, 한 브랜드는 담당자를 여럿 둘 수 있습니다.
CREATE TABLE `brand_manager` (
  `member_id` bigint NOT NULL,
  `brand_id` bigint NOT NULL,
  `joined_at` datetime(6) NOT NULL,
  PRIMARY KEY (`member_id`),
  KEY `idx_brand_manager_brand` (`brand_id`),
  CONSTRAINT `fk_brand_manager_member` FOREIGN KEY (`member_id`) REFERENCES `member` (`id`),
  CONSTRAINT `fk_brand_manager_brand` FOREIGN KEY (`brand_id`) REFERENCES `brand` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 브랜드마다 초대는 하나만 쓸 수 있습니다. 초대 코드는 원래 값 대신 SHA-256 해시만 저장합니다.
CREATE TABLE `brand_invite` (
  `brand_id` bigint NOT NULL,
  `code_hash` char(64) NOT NULL,
  `expires_at` datetime(6) NOT NULL,
  PRIMARY KEY (`brand_id`),
  UNIQUE KEY `uk_brand_invite_code` (`code_hash`),
  CONSTRAINT `fk_brand_invite_brand` FOREIGN KEY (`brand_id`) REFERENCES `brand` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
