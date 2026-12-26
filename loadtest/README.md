# 부하 테스트

[k6](https://grafana.com/docs/k6/)로 느린 구간을 찾고 개선 전후를 비교합니다. 데이터를 많이 넣고 주문도 만들므로 **전용 DB에서만** 실행하세요.

- `seed.sql`: 상품 2만 개, 회원 2만 명, 1년 치 주문 20만 건, 리뷰 약 9만 개
- `read.js`: 상품 목록, 필터, 상세, 랭킹, 매출 현황을 하나씩 차례로 측정
- `write.js`: 한 상품에 몰리는 주문, 나뉜 주문, 품절되는 주문, 선착순 쿠폰을 측정하고 재고와 쿠폰이 수량을 넘지 않는지 확인

## 실행

저장소 맨 위 폴더에서 PowerShell로 실행합니다. Docker와 k6가 필요합니다.

```powershell
docker run -d --name gyeol-load -p 127.0.0.1:3307:3306 -e MYSQL_ROOT_PASSWORD=load-root -e MYSQL_DATABASE=gyeol -e MYSQL_USER=gyeol -e MYSQL_PASSWORD=load-pass mysql:9.7
```

DB가 켜지면 다른 창에서 백엔드를 켭니다. 샘플 상품은 넣지 않습니다.

```powershell
cd backend
$env:DB_URL = 'jdbc:mysql://localhost:3307/gyeol'
$env:DB_USERNAME = 'gyeol'
$env:DB_PASSWORD = 'load-pass'
$env:APP_SEED_ENABLED = 'false'
$env:ADMIN_EMAIL = 'admin@example.com'
$env:ADMIN_PASSWORD = 'admin-pass-1'
.\gradlew.bat bootRun
```

백엔드가 테이블을 만든 뒤에 데이터를 넣고 측정합니다.

```powershell
docker cp loadtest/seed.sql gyeol-load:/seed.sql
docker exec gyeol-load sh -c "mysql --default-character-set=utf8mb4 -uroot -pload-root gyeol < /seed.sql"
k6 run loadtest/read.js
k6 run loadtest/write.js
docker rm -f -v gyeol-load   # 다 쓴 뒤
```

`-e ONLY=list,ranking_weekly`로 일부만 재고, `-e SECONDS=10`으로 측정 시간을, `-e VUS=20`으로 동시 사용자 수를 바꿉니다. 서버를 막 켰을 때는 느리게 나오므로 두 번째 결과부터 비교합니다.

## 2026-12-27 결과

CPU 4코어 환경 하나에서 k6, 서버, MySQL을 함께 돌렸습니다. 실제 서비스 성능이 아니라 전후를 비교하는 값입니다. 조회는 10명(매출 현황은 2명)이 쉬지 않고 요청했습니다.

| 대상 | p95 전(ms) | p95 후(ms) | 초당 처리 전 | 초당 처리 후 |
|---|---|---|---|---|
| 랭킹 1일 | 6,699 | 238 | 1.6 | 56.3 |
| 랭킹 7일 | 6,893 | 439 | 1.6 | 35.3 |
| 랭킹 30일 | 6,891 | 868 | 1.6 | 16.4 |
| 매출 현황 30일 | 911 | 535 | 2.3 | 5.1 |
| 매출 현황 1년 | 5,448 | 2,431 | 0.4 | 1.1 |
| 상품 목록 | 372 | 74 | 40.7 | 212.7 |
| 상품 목록(분류, 최신순) | 160 | 108 | 100.5 | 130.7 |
| 상품 목록 51쪽 | 244 | 60 | 54.7 | 246.2 |
| 상품 목록(사이즈, 가격순) | 228 | 193 | 59.5 | 68.7 |
| 검색 | 226 | 72 | 57.1 | 232.7 |
| 상품 목록(브랜드, 가격, 사이즈) | 25 | 22 | 653.0 | 735.0 |
| 필터 항목 | 338 | 348 | 41.1 | 43.2 |
| 브랜드 목록 | 218 | 212 | 70.0 | 72.2 |
| 상품 상세 | 26 | 21 | 832.2 | 831.2 |
| 비슷한 상품 | 69 | 100 | 224.9 | 173.4 |
| 재고 현황 | 151 | 170 | 18.0 | 16.5 |

오류는 없었습니다. 표 아래쪽의 필터 항목, 브랜드 목록, 상품 상세, 비슷한 상품, 재고 현황은 뚜렷하게 달라지지 않았고, 이 정도 차이는 측정할 때마다 생깁니다.

주문은 바꾸지 않았습니다. 30명이 주문할 때 여러 상품이면 초당 약 180~255건, 한 상품에 몰리면 약 95~137건이고(서버를 막 켰을 때 제외), 고치기 전후로 차이가 없었습니다. 재고 200개에 주문이 몰려도 200개만 팔렸고, 쿠폰 200장에 600명이 몰려도 200장만 나갔습니다.
