-- Flyway를 넣기 전에 JPA가 만들던 스키마입니다. 이미 적용된 파일은 고치지 말고 새 버전을 추가하세요.

CREATE TABLE `member` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `email` varchar(190) NOT NULL,
  `name` varchar(30) NOT NULL,
  `password_hash` varchar(255) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKmbmcqelty0fbrvxp1q58dn57t` (`email`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `brand` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(50) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKrdxh7tq2xs66r485cc8dkxt77` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `product` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `category` enum('BAG','OUTER','PANTS','SHOES','TOP') NOT NULL,
  `color_hex` varchar(7) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `description` varchar(1000) NOT NULL,
  `discount_rate` int NOT NULL,
  `list_price` int NOT NULL,
  `name` varchar(100) NOT NULL,
  `sale_price` int NOT NULL,
  `sales_count` bigint NOT NULL,
  `brand_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_product_category` (`category`),
  KEY `FKs6cydsualtsrprvlf2bb3lcam` (`brand_id`),
  CONSTRAINT `FKs6cydsualtsrprvlf2bb3lcam` FOREIGN KEY (`brand_id`) REFERENCES `brand` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `product_option` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `size_name` varchar(20) NOT NULL,
  `stock` int NOT NULL,
  `product_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKbtguklblnf6gfarkyios78yn7` (`product_id`,`size_name`),
  CONSTRAINT `FKn4hmm6ex1vgn60c6uiqte400f` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `cart_item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `quantity` int NOT NULL,
  `member_id` bigint NOT NULL,
  `option_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKsld6hyld6kiiy6wj1kg12xtcp` (`member_id`,`option_id`),
  KEY `FKi7l4r8p7gwhghrdjwdrdl9lyw` (`option_id`),
  CONSTRAINT `FK7t2otqau9itdooqxoe4nyev1j` FOREIGN KEY (`member_id`) REFERENCES `member` (`id`),
  CONSTRAINT `FKi7l4r8p7gwhghrdjwdrdl9lyw` FOREIGN KEY (`option_id`) REFERENCES `product_option` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `coupon` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `discount_type` enum('FIXED','PERCENT') NOT NULL,
  `discount_value` int NOT NULL,
  `expires_at` datetime(6) NOT NULL,
  `issued_quantity` int NOT NULL,
  `max_discount_price` int DEFAULT NULL,
  `min_order_price` int NOT NULL,
  `name` varchar(50) NOT NULL,
  `total_quantity` int NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `member_coupon` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `used_at` datetime(6) DEFAULT NULL,
  `coupon_id` bigint NOT NULL,
  `member_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKr6diw2jfkcdjd55b0a02bswwy` (`member_id`,`coupon_id`),
  KEY `FKkxw7ja7v55gk4a368w3gs6s0j` (`coupon_id`),
  CONSTRAINT `FKf8n3lu0dfwmhvcikamg220lgg` FOREIGN KEY (`member_id`) REFERENCES `member` (`id`),
  CONSTRAINT `FKkxw7ja7v55gk4a368w3gs6s0j` FOREIGN KEY (`coupon_id`) REFERENCES `coupon` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `orders` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `address` varchar(200) NOT NULL,
  `coupon_name` varchar(50) DEFAULT NULL,
  `discount_price` bigint NOT NULL,
  `ordered_at` datetime(6) NOT NULL,
  `phone` varchar(20) NOT NULL,
  `receiver_name` varchar(30) NOT NULL,
  `status` enum('PAID') NOT NULL,
  `total_price` bigint NOT NULL,
  `member_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKpktxwhj3x9m4gth5ff6bkqgeb` (`member_id`),
  CONSTRAINT `FKpktxwhj3x9m4gth5ff6bkqgeb` FOREIGN KEY (`member_id`) REFERENCES `member` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `order_item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `brand_name` varchar(50) NOT NULL,
  `category` enum('BAG','OUTER','PANTS','SHOES','TOP') NOT NULL,
  `color_hex` varchar(7) NOT NULL,
  `product_id` bigint NOT NULL,
  `product_name` varchar(100) NOT NULL,
  `quantity` int NOT NULL,
  `size_name` varchar(20) NOT NULL,
  `unit_price` int NOT NULL,
  `order_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_order_item_product` (`product_id`),
  KEY `FKt4dc2r9nbvbujrljv3e23iibt` (`order_id`),
  CONSTRAINT `FKt4dc2r9nbvbujrljv3e23iibt` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `review` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `content` varchar(1000) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `rating` int NOT NULL,
  `member_id` bigint NOT NULL,
  `product_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKng1cgw5f300xxh4f40q2973lp` (`product_id`,`member_id`),
  KEY `FKk0ccx5i4ci2wd70vegug074w1` (`member_id`),
  CONSTRAINT `FKiyof1sindb9qiqr9o8npj8klt` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`),
  CONSTRAINT `FKk0ccx5i4ci2wd70vegug074w1` FOREIGN KEY (`member_id`) REFERENCES `member` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `wish` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `member_id` bigint NOT NULL,
  `product_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKimrh37c61jscdegh9fi3jbpix` (`member_id`,`product_id`),
  KEY `FKh3bvkvkslnehbxqma1x2eynqb` (`product_id`),
  CONSTRAINT `FK70nrc4a6uvljrtemsn80eq1gd` FOREIGN KEY (`member_id`) REFERENCES `member` (`id`),
  CONSTRAINT `FKh3bvkvkslnehbxqma1x2eynqb` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
