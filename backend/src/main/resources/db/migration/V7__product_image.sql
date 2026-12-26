-- 사진 파일은 image에 한 번만 저장하고, 쓰는 쪽은 id만 갖습니다. 상품 말고 다른 곳의 사진도 여기에 넣습니다.
CREATE TABLE `image` (
  `id` char(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `content` mediumblob NOT NULL,
  `content_type` varchar(20) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `product_image` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `image_id` char(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `sort_order` int NOT NULL,
  `product_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_product_image_image` (`image_id`),
  KEY `idx_product_image_product` (`product_id`),
  CONSTRAINT `fk_product_image_image` FOREIGN KEY (`image_id`) REFERENCES `image` (`id`),
  CONSTRAINT `fk_product_image_product` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 주문할 때의 대표 사진. 다른 주문 정보처럼 값을 복사해 두므로 외래 키는 걸지 않습니다.
ALTER TABLE `order_item`
  ADD COLUMN `image_id` char(36) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL,
  ADD INDEX `idx_order_item_image` (`image_id`);
