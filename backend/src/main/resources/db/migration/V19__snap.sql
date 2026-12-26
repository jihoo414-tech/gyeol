-- 회원이 올리는 코디 스냅입니다. 사진 파일은 image에 있고 여기에는 id만 둡니다.
CREATE TABLE `snap` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `member_id` bigint NOT NULL,
  `image_id` char(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `content` varchar(500) NOT NULL,
  `hidden` bit(1) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_snap_image` (`image_id`),
  KEY `idx_snap_member` (`member_id`, `created_at`),
  CONSTRAINT `fk_snap_member` FOREIGN KEY (`member_id`) REFERENCES `member` (`id`),
  CONSTRAINT `fk_snap_image` FOREIGN KEY (`image_id`) REFERENCES `image` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 사진 속 상품. 고른 순서대로 보입니다.
CREATE TABLE `snap_product` (
  `snap_id` bigint NOT NULL,
  `sort_order` int NOT NULL,
  `product_id` bigint NOT NULL,
  PRIMARY KEY (`snap_id`, `sort_order`),
  UNIQUE KEY `uk_snap_product` (`product_id`, `snap_id`),
  CONSTRAINT `fk_snap_product_snap` FOREIGN KEY (`snap_id`) REFERENCES `snap` (`id`),
  CONSTRAINT `fk_snap_product_product` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 스냅을 지우는 동안 들어온 좋아요와 신고가 삭제를 막지 않도록 DB가 함께 지웁니다.
CREATE TABLE `snap_like` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `snap_id` bigint NOT NULL,
  `member_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_snap_like` (`snap_id`, `member_id`),
  KEY `idx_snap_like_member` (`member_id`),
  CONSTRAINT `fk_snap_like_snap` FOREIGN KEY (`snap_id`) REFERENCES `snap` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_snap_like_member` FOREIGN KEY (`member_id`) REFERENCES `member` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `snap_report` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `snap_id` bigint NOT NULL,
  `member_id` bigint NOT NULL,
  `reason` enum('ADVERTISEMENT','ETC','INAPPROPRIATE','STOLEN') NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `handled_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_snap_report` (`snap_id`, `member_id`),
  KEY `idx_snap_report_member` (`member_id`),
  KEY `idx_snap_report_handled_at` (`handled_at`),
  CONSTRAINT `fk_snap_report_snap` FOREIGN KEY (`snap_id`) REFERENCES `snap` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_snap_report_member` FOREIGN KEY (`member_id`) REFERENCES `member` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
