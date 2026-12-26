-- 리뷰에 붙인 사진. 파일은 image에 있고 여기에는 id만 둡니다.
CREATE TABLE `review_image` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `image_id` char(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `review_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_review_image_image` (`image_id`),
  KEY `idx_review_image_review` (`review_id`),
  CONSTRAINT `fk_review_image_image` FOREIGN KEY (`image_id`) REFERENCES `image` (`id`),
  CONSTRAINT `fk_review_image_review` FOREIGN KEY (`review_id`) REFERENCES `review` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
