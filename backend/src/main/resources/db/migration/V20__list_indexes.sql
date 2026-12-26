-- 상품 목록의 기본 정렬(많이 팔린 순)에서 모든 상품을 읽고 정렬하지 않게 합니다.
ALTER TABLE `product`
  ADD INDEX `idx_product_sales_count` (`sales_count`);
-- 상품마다 평균 별점과 리뷰 수를 셀 때 리뷰 내용까지 읽지 않게 합니다.
ALTER TABLE `review`
  ADD INDEX `idx_review_product_rating` (`product_id`, `rating`);
