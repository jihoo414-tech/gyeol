-- 인기순으로 볼 때마다 모든 스냅의 좋아요를 세지 않도록 수를 저장합니다.
ALTER TABLE `snap` ADD COLUMN `like_count` bigint NOT NULL DEFAULT 0;

UPDATE `snap` s SET s.`like_count` = (SELECT COUNT(*) FROM `snap_like` l WHERE l.`snap_id` = s.`id`);

ALTER TABLE `snap` ADD INDEX `idx_snap_popular` (`hidden`, `like_count`, `id`);
