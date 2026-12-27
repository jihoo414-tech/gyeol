-- 부하 테스트용 데이터입니다. 비어 있는 부하 테스트 전용 DB에만 넣으세요.
-- 상품 2만 개, 옵션 8만 개, 회원 2만 명, 1년 치 주문 20만 건, 리뷰 약 9만 개를 만듭니다.
-- 값은 번호로 정하므로 다시 만들어도 같습니다. 주문 날짜만 넣는 시각을 기준으로 정해집니다.
SET SESSION cte_max_recursion_depth = 1000000;
SET SESSION time_zone = '+00:00';

CREATE TABLE seq (n int PRIMARY KEY);
INSERT INTO seq WITH RECURSIVE s AS (SELECT 1 AS n UNION ALL SELECT n + 1 FROM s WHERE n < 200000) SELECT n FROM s;

INSERT INTO brand (id, name) SELECT n, CONCAT('브랜드 ', LPAD(n, 3, '0')) FROM seq WHERE n <= 200;

INSERT INTO product (id, category, sub_category, color_hex, created_at, description, discount_rate, list_price, name,
                     sale_price, sales_count, brand_id, on_sale)
SELECT n, cat, sub, '#8A6B45', UTC_TIMESTAMP(6) - INTERVAL (CRC32(CONCAT('created', n)) % 525600) MINUTE,
       REPEAT('부하 테스트용 상품 설명입니다. ', 5), discount, list, CONCAT(word, ' ', kind, ' ', n),
       FLOOR(list * (100 - discount) / 1000) * 10, 0, 1 + CRC32(CONCAT('brand', n)) % 200, n % 50 <> 0
FROM (SELECT n,
             ELT(1 + n % 5, 'TOP', 'OUTER', 'PANTS', 'SHOES', 'BAG') AS cat,
             ELT(1 + n % 10, 'TSHIRT', 'JACKET', 'DENIM', 'SNEAKERS', 'TOTE_BAG',
                 'KNIT', 'COAT', 'SLACKS', 'BOOTS', 'BACKPACK') AS sub,
             ELT(1 + n % 10, '티셔츠', '재킷', '데님', '스니커즈', '토트백', '니트', '코트', '슬랙스', '부츠', '백팩') AS kind,
             ELT(1 + CRC32(CONCAT('word', n)) % 6, '워시드', '헤비', '소프트', '와이드', '클래식', '데일리') AS word,
             (CRC32(CONCAT('discount', n)) % 6) * 10 AS discount,
             20000 + (CRC32(CONCAT('price', n)) % 280) * 1000 AS list
      FROM seq WHERE n <= 20000) p;

INSERT INTO product_option (id, size_name, stock, product_id)
SELECT (p.n - 1) * 4 + s.n,
       CASE p.n % 5 WHEN 2 THEN ELT(s.n, '28', '30', '32', '34') WHEN 3 THEN ELT(s.n, '250', '260', '270', '280')
                    ELSE ELT(s.n, 'S', 'M', 'L', 'XL') END,
       IF(CRC32(CONCAT('stock', p.n, '-', s.n)) % 10 = 0, 0, 1 + CRC32(CONCAT('stock', p.n, '-', s.n)) % 200), p.n
FROM seq p JOIN seq s ON s.n <= 4 WHERE p.n <= 20000;

-- 비밀번호는 모두 load-pass-1입니다. 로그인 속도가 결과에 섞이지 않게 해시하지 않습니다.
INSERT INTO member (id, email, name, password_hash, role, point_balance)
SELECT 1000 + n, CONCAT('load', n, '@example.com'), '부하테스트', '{noop}load-pass-1', 'USER', 0 FROM seq WHERE n <= 20000;

-- 최근 5일은 배송 중이고, 그 전은 배송이 끝났습니다. 7%는 취소한 주문입니다.
INSERT INTO orders (id, address, discount_price, ordered_at, delivered_at, phone, receiver_name, status, total_price,
                    member_id, used_points, reward_points)
SELECT n, '서울시 테스트로 1', 0, at, IF(status = 'DELIVERED', at + INTERVAL 3 DAY, NULL), '010-0000-0000', '부하테스트',
       status, 0, 1001 + CRC32(CONCAT('member', n)) % 20000, 0, 0
FROM (SELECT n, at, CASE WHEN n % 100 < 7 THEN 'CANCELED'
                         WHEN at < UTC_TIMESTAMP(6) - INTERVAL 5 DAY THEN 'DELIVERED'
                         ELSE ELT(1 + n % 3, 'PAID', 'PREPARING', 'SHIPPING') END AS status
      FROM (SELECT n, UTC_TIMESTAMP(6) - INTERVAL (200000 - n) * 157 SECOND AS at FROM seq) t) o;

-- 주문마다 상품 1~3개이고, 번호가 작은 상품이 훨씬 많이 팔립니다.
CREATE TABLE seed_item AS
SELECT o.n AS order_id, 1 + CRC32(CONCAT('quantity', o.n, '-', k.n)) % 2 AS quantity,
       1 + FLOOR(POW(CRC32(CONCAT('item', o.n, '-', k.n)) / 4294967296, 3) * 20000) AS product_id
FROM seq o JOIN seq k ON k.n <= 1 + o.n % 3;

INSERT INTO shipment (order_id, brand_id, status, delivered_at)
SELECT DISTINCT o.id, p.brand_id, o.status, o.delivered_at
FROM seed_item i JOIN orders o ON o.id = i.order_id JOIN product p ON p.id = i.product_id
ORDER BY o.id;

INSERT INTO order_item (brand_name, category, color_hex, product_id, product_name, quantity, size_name, unit_price, order_id,
                        shipment_id, returned_quantity)
SELECT b.name, p.category, p.color_hex, p.id, p.name, i.quantity, IF(p.category = 'PANTS', '30', IF(p.category = 'SHOES', '260', 'M')),
       p.sale_price, i.order_id, s.id, 0
FROM seed_item i JOIN product p ON p.id = i.product_id JOIN brand b ON b.id = p.brand_id
JOIN shipment s ON s.order_id = i.order_id AND s.brand_id = p.brand_id
ORDER BY i.order_id;

UPDATE orders o JOIN (SELECT order_id, SUM(unit_price * quantity) AS price FROM order_item GROUP BY order_id) i
  ON i.order_id = o.id SET o.total_price = i.price;
UPDATE product p JOIN (SELECT i.product_id, SUM(i.quantity) AS sold FROM order_item i JOIN orders o ON o.id = i.order_id
  WHERE o.status <> 'CANCELED' GROUP BY i.product_id) s ON s.product_id = p.id SET p.sales_count = s.sold;

-- 배송이 끝난 상품의 5%는 반품했습니다.
INSERT INTO order_return (order_item_id, quantity, reason, status, refund_price, requested_at, processed_at)
SELECT i.id, 1, 'SIZE', 'COMPLETED', i.unit_price, o.delivered_at + INTERVAL 1 DAY, o.delivered_at + INTERVAL 2 DAY
FROM order_item i JOIN orders o ON o.id = i.order_id WHERE o.status = 'DELIVERED' AND i.id % 20 = 0;
UPDATE order_item i JOIN order_return r ON r.order_item_id = i.id SET i.returned_quantity = 1;

INSERT IGNORE INTO review (content, created_at, rating, member_id, product_id)
SELECT '부하 테스트용 리뷰입니다. 사이즈가 잘 맞고 색도 사진과 같습니다.', o.ordered_at + INTERVAL 4 DAY,
       1 + CRC32(CONCAT('rating', i.id)) % 5, o.member_id, i.product_id
FROM order_item i JOIN orders o ON o.id = i.order_id WHERE o.status = 'DELIVERED' AND i.id % 4 = 0;

DROP TABLE seq, seed_item;
ANALYZE TABLE brand, product, product_option, member, orders, shipment, order_item, order_return, review;
