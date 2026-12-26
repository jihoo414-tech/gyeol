-- 상품을 하위 분류로 나눕니다. category는 하위 분류에 맞춰 함께 저장합니다.
ALTER TABLE `product`
  ADD COLUMN `sub_category` enum('BACKPACK','BAG_ETC','BOOTS','CARDIGAN','CARGO_PANTS','COAT','COTTON_PANTS','CROSSBODY_BAG','DENIM','DRESS_SHOES','HOODIE','JACKET','KNIT','OUTDOOR_SHOES','OUTER_ETC','PADDING','PANTS_ETC','SANDALS','SHIRT','SHOES_ETC','SHORTS','SHOULDER_BAG','SLACKS','SNEAKERS','SWEATSHIRT','TOP_ETC','TOTE_BAG','TRAINING_PANTS','TSHIRT') DEFAULT NULL;

-- 샘플 상품은 이름으로 나누고, 직접 등록한 상품은 '기타'로 두어 관리자 화면에서 고르게 합니다.
UPDATE `product` SET `sub_category` = CASE
  WHEN `category` = 'TOP' AND `name` = '워시드 코튼 티셔츠' THEN 'TSHIRT'
  WHEN `category` = 'TOP' AND `name` = '브이넥 라이트 니트' THEN 'KNIT'
  WHEN `category` = 'TOP' AND `name` = '헤비 저지 스웨트셔츠' THEN 'SWEATSHIRT'
  WHEN `category` = 'TOP' AND `name` = '물결 조직 풀오버' THEN 'KNIT'
  WHEN `category` = 'OUTER' AND `name` = '캔버스 워크 재킷' THEN 'JACKET'
  WHEN `category` = 'OUTER' AND `name` = '소프트 울 하프 코트' THEN 'COAT'
  WHEN `category` = 'OUTER' AND `name` = '경량 패딩 재킷' THEN 'PADDING'
  WHEN `category` = 'OUTER' AND `name` = '코듀로이 셔츠 재킷' THEN 'JACKET'
  WHEN `category` = 'PANTS' AND `name` = '와이드 턱 팬츠' THEN 'SLACKS'
  WHEN `category` = 'PANTS' AND `name` = '생지 스트레이트 데님' THEN 'DENIM'
  WHEN `category` = 'PANTS' AND `name` = '이지 밴딩 팬츠' THEN 'COTTON_PANTS'
  WHEN `category` = 'PANTS' AND `name` = '퍼티그 카고 팬츠' THEN 'CARGO_PANTS'
  WHEN `category` = 'SHOES' AND `name` = '스웨이드 로우 스니커즈' THEN 'SNEAKERS'
  WHEN `category` = 'SHOES' AND `name` = '트레일 하이킹 슈즈' THEN 'OUTDOOR_SHOES'
  WHEN `category` = 'SHOES' AND `name` = '라운드 토 더비' THEN 'DRESS_SHOES'
  WHEN `category` = 'BAG' AND `name` = '데일리 캔버스 토트' THEN 'TOTE_BAG'
  WHEN `category` = 'BAG' AND `name` = '롤탑 백팩' THEN 'BACKPACK'
  WHEN `category` = 'BAG' AND `name` = '반달 숄더백' THEN 'SHOULDER_BAG'
  ELSE CONCAT(`category`, '_ETC')
END;

ALTER TABLE `product`
  MODIFY COLUMN `sub_category` enum('BACKPACK','BAG_ETC','BOOTS','CARDIGAN','CARGO_PANTS','COAT','COTTON_PANTS','CROSSBODY_BAG','DENIM','DRESS_SHOES','HOODIE','JACKET','KNIT','OUTDOOR_SHOES','OUTER_ETC','PADDING','PANTS_ETC','SANDALS','SHIRT','SHOES_ETC','SHORTS','SHOULDER_BAG','SLACKS','SNEAKERS','SWEATSHIRT','TOP_ETC','TOTE_BAG','TRAINING_PANTS','TSHIRT') NOT NULL,
  ADD INDEX `idx_product_sub_category` (`sub_category`);
