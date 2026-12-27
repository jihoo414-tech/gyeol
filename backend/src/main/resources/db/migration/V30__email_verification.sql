-- 이메일이 본인 것인지 확인한 시각. 비어 있으면 로그인과 주문은 되지만 알림 메일은 보내지 않습니다.
-- 이미 가입한 회원은 확인한 적이 없으므로 비워 둡니다. 관리자는 서버 설정에 직접 넣은 이메일이라 확인한 것으로 봅니다.
ALTER TABLE `member` ADD COLUMN `email_verified_at` datetime(6) DEFAULT NULL;
UPDATE `member` SET `email_verified_at` = UTC_TIMESTAMP(6) WHERE `role` = 'ADMIN';

-- 인증번호처럼 늦게 가면 쓸모없는 메일의 기한
ALTER TABLE `mail_message` ADD COLUMN `expires_at` datetime(6) DEFAULT NULL;

-- 이메일마다 마지막으로 보낸 인증번호 하나. 가입하기 전에도 만들므로 member를 참조하지 않습니다.
-- 이메일의 콜레이션은 member.email과 같아야 합니다(V21).
CREATE TABLE `email_code` (
  `email` varchar(190) NOT NULL,
  `code_hash` varchar(255) NOT NULL,
  `attempts` int NOT NULL,
  `expires_at` datetime(6) NOT NULL,
  PRIMARY KEY (`email`),
  KEY `idx_email_code_expires_at` (`expires_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 비밀번호 재설정 링크. DB가 새어 나가도 쓸 수 없게 해시만 남깁니다.
CREATE TABLE `password_reset` (
  `token_hash` char(64) NOT NULL,
  `member_id` bigint NOT NULL,
  `expires_at` datetime(6) NOT NULL,
  PRIMARY KEY (`token_hash`),
  KEY `idx_password_reset_expires_at` (`expires_at`),
  CONSTRAINT `fk_password_reset_member` FOREIGN KEY (`member_id`) REFERENCES `member` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 인증번호와 재설정 메일을 요청한 횟수. 가입하지 않은 이메일로 요청한 것도 남습니다.
CREATE TABLE `mail_request` (
  `email` varchar(190) NOT NULL,
  `attempts` int NOT NULL,
  `started_at` datetime(6) NOT NULL,
  PRIMARY KEY (`email`),
  KEY `idx_mail_request_started_at` (`started_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
