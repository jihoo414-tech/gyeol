-- 로그인 시도 횟수. 가입하지 않은 이메일로 시도한 것도 남습니다.
-- member.email과 같은 콜레이션을 써야 합니다. 다르면 "é"와 "e"처럼 같은 회원을 찾는 주소를 바꿔 가며 제한을 피할 수 있습니다.
CREATE TABLE `login_attempt` (
  `email` varchar(190) NOT NULL,
  `attempts` int NOT NULL,
  `started_at` datetime(6) NOT NULL,
  PRIMARY KEY (`email`),
  KEY `idx_login_attempt_started_at` (`started_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
