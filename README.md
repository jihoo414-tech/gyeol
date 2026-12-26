# 결 (GYEOL)

가상의 브랜드와 상품으로 만든 학습용 패션 커머스입니다. 실제 결제나 배송은 이루어지지 않습니다.

[기능](#기능) · [구조](#구조) · [가정한 규칙](#가정한-규칙) · [실행](#실행) · [검사](#검사) · [작업 방식](#작업-방식)

## 기능

### 고객

| 영역 | 할 수 있는 일 |
|---|---|
| 회원 | 가입, 로그인, 배송지 관리, 회원 등급 확인 |
| 상품 찾기 | 분류와 하위 분류, 검색, 정렬, 브랜드·사이즈·가격 필터, 브랜드별 상품, 1일·7일·30일 판매 랭킹 |
| 다시 보기 | 찜, 최근 본 상품, 비슷한 상품 추천, 품절된 사이즈의 재입고 알림 |
| 주문 | 장바구니에서 골라 모의 주문, 쿠폰과 적립금 사용, 배송 단계 확인, 배송 시작 전 취소 |
| 주문 뒤 | 상품별 반품과 사이즈 교환 신청, 처리 상태와 환불 금액 확인 |
| 혜택 | 선착순 쿠폰, 등급 전용 쿠폰, 구매와 리뷰 적립금 |
| 한정 발매 | 정한 시각에 판매 시작, 한 사람당 구매 수량 제한 |
| 리뷰와 문의 | 별점과 사진 리뷰, 상품 문의와 비밀글 |
| 코디 스냅 | 코디 사진에 상품을 연결해 올리기, 좋아요, 신고 |

### 관리자

| 메뉴 | 할 수 있는 일 |
|---|---|
| 매출 | 기간별 순매출, 많이 팔린 상품, 반품률, 품절 임박 재고 |
| 상품 | 등록과 수정, 사진, 재고 조정, 판매 중지, 한정 발매 설정 |
| 주문 | 배송 단계 바꾸기 |
| 반품·교환 | 신청 완료 처리와 거절 |
| 쿠폰 | 발행과 발급 중지 |
| 문의 | 답변 쓰기와 고치기 |
| 스냅 | 신고 확인, 숨기기와 다시 보이기 |

## 구조

| 영역 | 사용 기술 |
|---|---|
| 프론트엔드 | Next.js 16, TypeScript, Tailwind CSS 4 |
| 백엔드 | Java 25, Spring Boot 4.2, Spring Security, Spring Data JPA, Lombok |
| DB | MySQL 9.7, Flyway |
| 테스트 | JUnit, Testcontainers, Playwright |

```mermaid
flowchart LR
  B["브라우저"] -->|"화면, /api 요청"| N["Next.js (3000)"]
  N -->|"/api 요청 전달, 상품 화면용 조회"| S["Spring Boot (8080)"]
  S --> D[(MySQL)]
```

브라우저는 Next.js 주소로만 요청하고, Next.js가 `/api` 요청을 백엔드로 넘깁니다. 상품, 브랜드, 랭킹처럼 누구나 같은 내용을 보는 화면은 Next.js 서버가 데이터를 가져옵니다. 장바구니나 주문처럼 회원마다 다른 화면은 브라우저가 가져옵니다.

### 폴더

```text
backend/src/main/java/com/gyeol/shop/
  member, address           회원과 로그인, 배송지
  product, image            상품과 재고, 한정 발매, 사진
  ranking, recommend        판매 랭킹, 최근 본 상품과 비슷한 상품
  cart, wish, restock       장바구니, 찜, 재입고 알림
  order                     주문, 취소, 반품과 교환
  coupon, point, grade      쿠폰, 적립금, 회원 등급
  review, question, snap    리뷰, 상품 문의, 코디 스냅
  sales                     관리자 매출 현황
  config, common            보안 설정, 샘플 데이터, 오류 응답
backend/src/main/resources/db/migration/   테이블 변경 기록

frontend/src/
  app/                      화면. 폴더 이름이 주소이고 관리자 화면은 app/admin
  components/               여러 화면이 함께 쓰는 부품
  lib/                      API 호출, 타입, 표시 형식
frontend/e2e/               브라우저 테스트
loadtest/                   부하 테스트와 개선 전후 수치
```

### 코드를 고칠 때 지킬 점

- **잠그는 순서**: 주문은 재고, 쿠폰, 적립금을 한 트랜잭션에서 바꾸고 행을 잠가 초과 판매와 중복 주문을 막습니다. 서로 기다리다 멈추지 않도록 장바구니나 주문, 재고, 쿠폰, 회원, 상품 순서로 잠급니다.
- **재고 되돌리기**: 취소나 반품으로 재고를 되돌릴 때는 `StockService.restore`를 씁니다. 그래야 재입고 알림이 빠지지 않습니다.
- **로그인과 권한**: 세션 쿠키로 로그인하고, 바꾸는 요청에는 CSRF 토큰이 필요합니다. `/api/admin`은 관리자만 쓸 수 있습니다. 규칙은 `SecurityConfig`에 있습니다.
- **사진**: 파일을 MySQL의 `image` 테이블에 저장합니다. 외부 저장소 없이 실행하려고 고른 방식이라, 사진이 많아지면 옮기는 것이 좋습니다.
- **지나온 화면**: Next.js가 지나온 화면을 숨긴 채 남겨 둡니다. 작업이 끝나면 입력값을 직접 비워야 합니다. 회원이 바뀌면 `MemberScope`가 화면을 새로 만듭니다.

## 가정한 규칙

정해진 정책이 없어 구현하면서 가정한 규칙입니다. 바꾸려면 오른쪽 코드부터 보면 됩니다.

### 주문 뒤 처리

| 항목 | 규칙 | 코드 |
|---|---|---|
| 신청 기간 | 사유와 관계없이 배송 완료 후 7일 안에 반품이나 교환 신청 | `Order` |
| 환불 금액 | 쿠폰 할인과 쓴 적립금을 상품 금액 비율로 나눠서 뺌. 쓴 적립금은 적립금으로 돌려줌. 반품 배송비 없음 | `Order` |
| 쿠폰 | 주문을 취소하면 돌려주고, 반품하면 돌려주지 않음 | `Order` |
| 재고 | 관리자가 완료 처리할 때 되돌림. 불량과 오배송은 되돌리지 않음 | `ReturnReason` |
| 교환 | 바꿀 사이즈의 재고를 신청할 때 잡아 두고, 거절하면 풀어 줌. 교환한 상품은 다시 반품하거나 교환할 수 없음 | `ReturnService` |

### 적립금과 등급

| 등급 | 최근 6개월 구매 금액 | 적립률 |
|---|---|---|
| 브론즈 | 0원부터 | 1% |
| 실버 | 20만 원부터 | 2% |
| 골드 | 50만 원부터 | 3% |
| 플래티넘 | 100만 원부터 | 5% |

| 항목 | 규칙 | 코드 |
|---|---|---|
| 구매 금액 | 최근 6개월 안에 배송 완료된 주문의 결제 금액에서 완료된 반품의 환불 금액을 뺌 | `GradeService` |
| 구매 적립 | 주문할 때의 등급으로 적립률을 정하고, 배송이 끝나면 쌓음 | `PointService` |
| 리뷰 적립 | 배송이 끝난 상품마다 한 번 500원. 리뷰를 지우거나 상품을 모두 반품하면 되돌림 | `PointService` |
| 사용 | 1원부터 결제 금액 전액까지. 유효 기간 없음 | `Order` |
| 되돌리기 | 반품하면 쌓인 구매 적립도 비율대로 되돌림. 이미 썼으면 잔액이 음수가 될 수 있음 | `Order` |
| 등급 쿠폰 | 받을 때만 등급을 확인하고, 받은 뒤 등급이 내려가도 쓸 수 있음 | `CouponService` |

### 상품과 재입고

| 항목 | 규칙 | 코드 |
|---|---|---|
| 하위 분류 | 상품에는 하위 분류만 고르고, 분류는 거기서 정해짐 | `SubCategory` |
| 한정 발매 | 발매 전에도 상품은 보임. 구매 제한은 회원마다 사이즈를 합쳐서 세고, 취소하거나 반품이 완료된 수량은 뺌. 발매 시각을 바꾸면 그 시각부터 다시 셈 | `OrderService` |
| 재입고 알림 | 사이즈마다 신청하고 한 번만 알림. 이메일이나 문자 없이 사이트 안에서만 알림. 판매 중지 중에 들어온 재고는 다시 판매할 때 알림 | `RestockAlertService` |
| 최근 본 상품 | 브라우저에 20개까지 저장. 로그아웃하면 지우고, 다른 기기와 이어지지 않음 | `lib/recent.ts` |
| 비슷한 상품 | 하위 분류, 분류, 브랜드, 가까운 가격, 판매량 순서로 8개. 모두 품절된 상품은 뺌 | `RecommendRepository` |

### 리뷰와 코디 스냅

| 항목 | 규칙 | 코드 |
|---|---|---|
| 리뷰 | 취소하지 않은 주문이 있으면 배송 전이나 반품 뒤에도 쓸 수 있음. 상품마다 하나, 사진 5장까지 | `ReviewService` |
| 스냅 올리기 | 구매하지 않아도 가능. 사진 한 장에 상품 1~10개. 24시간에 10개까지. 수정은 없고 삭제만 가능 | `SnapService` |
| 스냅 신고 | 회원마다 한 번. 자동으로 숨기지 않고 관리자가 확인해서 정함. 숨겨도 사진 파일 주소는 계속 열림 | `SnapService` |

### 매출 현황

| 항목 | 규칙 | 코드 |
|---|---|---|
| 매출 날짜 | 한국 시간으로 주문한 날. 반품 환불도 주문한 날에서 빼므로 지난 매출이 나중에 줄 수 있음 | `SalesService` |
| 순매출 | 취소한 주문은 빼고, 쿠폰 할인과 쓴 적립금, 완료된 반품의 환불 금액을 뺌. 교환은 영향 없음 | `SalesService` |
| 반품률 | 배송이 끝난 상품 수량 가운데 반품이 완료된 수량 | `SalesService` |
| 품절 임박 | 남은 재고 1~5개 | `SalesService` |

## 실행

JDK 25와 Node.js 24가 필요합니다. 임시 MySQL과 테스트는 Docker도 씁니다. 명령은 Windows PowerShell 기준이고, macOS와 Linux에서는 `.\gradlew.bat` 대신 `./gradlew`를 씁니다.

### 1. 백엔드

Docker가 켜져 있으면 임시 MySQL과 함께 실행할 수 있습니다. 서버를 끄면 데이터도 사라집니다.

```powershell
cd backend
.\gradlew.bat bootTestRun
```

설치된 MySQL에 데이터를 남기려면 먼저 DB와 계정을 만듭니다.

```sql
CREATE DATABASE gyeol CHARACTER SET utf8mb4;
CREATE USER 'gyeol'@'localhost' IDENTIFIED BY '<직접 정한 비밀번호>';
GRANT ALL PRIVILEGES ON gyeol.* TO 'gyeol'@'localhost';
```

그다음 환경 변수를 넣고 실행합니다.

```powershell
$env:DB_PASSWORD = '<직접 정한 비밀번호>'
.\gradlew.bat bootRun
```

`DB_URL`과 `DB_USERNAME`도 환경 변수로 바꿀 수 있습니다. 상품이 없으면 처음 실행할 때 샘플 상품이 들어갑니다.

#### 관리자 계정

`bootTestRun`으로 켜면 임시 DB에 개발용 관리자 `admin@example.com` / `admin-pass-1`이 생깁니다.

`bootRun`은 기본 관리자가 없습니다. 아직 가입하지 않은 이메일로 환경 변수를 넣고 한 번 실행하면 계정이 만들어집니다.

```powershell
$env:ADMIN_EMAIL = '<관리자 이메일>'
$env:ADMIN_PASSWORD = '<8자 이상 비밀번호>'
```

#### 테이블 바꾸기

테이블은 백엔드를 켤 때 Flyway가 만듭니다. 바꾸려면 `backend/src/main/resources/db/migration`에 `V21__설명.sql`처럼 가장 큰 번호의 다음 번호로 파일을 추가합니다. 이미 적용된 파일은 고치지 않습니다. V8과 V15는 비어 있지만, 뒤늦게 채우면 이미 V20까지 적용한 DB에서 서버가 켜지지 않으므로 쓰지 않습니다.

### 2. 프론트엔드

```powershell
cd frontend
npm install
npm run dev
```

http://localhost:3000 에서 확인합니다. 백엔드 주소가 다르면 `BACKEND_URL` 환경 변수로 지정합니다.

## 검사

```powershell
cd backend
.\gradlew.bat test      # Docker 필요
```

```powershell
cd frontend
npm run lint
npm run build
npx playwright install chromium   # 처음 한 번만
npm run e2e                       # Docker 필요
```

`npm run e2e`는 백엔드와 프론트엔드를 켜고 브라우저로 주요 화면을 검사합니다. 8080과 3000 포트에 이미 켜 둔 서버가 있으면 그 서버를 그대로 쓰고, 테스트용 회원과 주문이 그 DB에 남습니다. 관리자 테스트는 `bootTestRun`으로 켠 서버에서만 통과합니다.

PR을 올리거나 `main`에 병합하면 GitHub Actions가 백엔드 테스트와 빌드, 프론트엔드 린트와 빌드, 브라우저 테스트를 자동으로 실행합니다.

느린 구간을 재는 방법과 결과는 [loadtest/README.md](loadtest/README.md)에 있습니다.

## 작업 방식

- 브랜치: GitHub Flow. `main`에서 `feat/...`, `fix/...` 브랜치를 만들고 PR로 병합합니다.
- 커밋: [Conventional Commits](https://www.conventionalcommits.org/ko/v1.0.0/). 예: `feat(order): 주문 취소 추가`
