# 결 (GYEOL)

가상의 브랜드와 상품으로 만든 학습용 패션 커머스입니다. 실제 결제나 배송은 이루어지지 않습니다.

## 기능

- 회원가입, 로그인, 로그아웃 (세션 쿠키, CSRF 보호)
- 상품 목록, 분류와 하위 분류, 검색, 정렬, 상세, 사진
- 브랜드, 사이즈(재고 있는 것만), 가격 필터와 브랜드별 상품 화면
- 장바구니 담기, 수량 변경, 삭제
- 선택한 상품 모의 주문, 주문 내역, 배송 단계 확인, 배송 시작 전 주문 취소
- 배송 완료 후 7일 안에 상품별 반품이나 사이즈 교환 신청, 처리 상태와 환불 금액 확인
- 배송지 추가, 수정, 삭제, 기본 배송지 정하기와 주문할 때 배송지 고르기
- 구매한 상품에 별점과 리뷰 쓰기, 수정, 삭제, 사진 올리기
- 상품 카드에 평균 별점과 리뷰 수 표시, 리뷰 최신순과 별점순 정렬
- 상품 문의와 비밀글, 내 문의 모아 보기
- 코디 스냅: 코디 사진에 상품을 연결해 올리고 그 상품으로 바로 가기, 좋아요, 신고
- 상품 찜하기와 찜 목록
- 최근 본 상품과 비슷한 상품 추천
- 품절된 사이즈 재입고 알림 신청과 알림 목록 (사이트 안에서만 알리고 이메일이나 문자는 보내지 않습니다)
- 선착순 쿠폰 받기와 주문할 때 쿠폰 할인
- 최근 6개월 구매 금액으로 정하는 회원 등급, 등급별 적립률과 등급 전용 쿠폰
- 구매와 리뷰로 적립금 쌓기, 주문할 때 쓰기, 취소와 반품에 맞춰 되돌리기
- 최근 1일, 7일, 30일 판매 랭킹
- 한정 발매: 정한 시각에 판매 시작, 한 사람당 구매 수량 제한
- 관리자: 상품 등록과 수정, 상품 사진 등록, 판매 중지, 재고 조정, 한정 발매 설정, 주문 배송 처리, 반품과 교환 처리, 쿠폰 발행, 상품 문의 답변, 신고된 스냅 숨기기
- 관리자 매출 현황: 기간별 순매출, 많이 팔린 상품, 반품률, 품절 임박 재고
- 동시 주문 시 재고 초과 판매와 중복 주문 방지

## 기술

| 영역 | 사용 기술 |
|---|---|
| 프론트엔드 | Next.js 16, TypeScript, Tailwind CSS 4 |
| 백엔드 | Java 25, Spring Boot 4.2, Spring Security, Spring Data JPA, Lombok |
| DB | MySQL 9.7, Flyway |
| 테스트 | JUnit, Testcontainers, Playwright |

## 실행

### 1. 백엔드

Docker만 켜져 있으면 임시 MySQL과 함께 실행할 수 있습니다. 서버를 끄면 데이터도 사라집니다.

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

테이블은 백엔드를 켤 때 Flyway가 만듭니다. 스키마를 바꾸려면 `backend/src/main/resources/db/migration`에 `V3__설명.sql`처럼 다음 번호의 파일을 추가합니다. 이미 적용된 파일은 고치지 않습니다.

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

## 작업 방식

- 브랜치: GitHub Flow. `main`에서 `feat/...`, `fix/...` 브랜치를 만들고 PR로 병합합니다.
- 커밋: [Conventional Commits](https://www.conventionalcommits.org/ko/v1.0.0/). 예: `feat(order): 주문 취소 추가`
