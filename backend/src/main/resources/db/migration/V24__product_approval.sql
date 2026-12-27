-- 브랜드 담당자가 등록한 상품은 관리자가 승인해야 팔 수 있습니다. 이미 있던 상품은 승인한 것으로 봅니다.
ALTER TABLE `product`
  ADD COLUMN `approval` enum('APPROVED','PENDING','REJECTED') NOT NULL DEFAULT 'APPROVED',
  ADD COLUMN `approval_reject_reason` varchar(200) DEFAULT NULL,
  ADD INDEX `idx_product_approval` (`approval`);
