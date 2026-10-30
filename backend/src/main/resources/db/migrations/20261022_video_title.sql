-- title 保存作品的完整文案，不能用 VARCHAR(1000) 截断；已有记录原样保留。
-- 可重复执行，已经是 MEDIUMTEXT / LONGTEXT 时不再改表。
SET @video_title_ddl = IF(EXISTS(
  SELECT 1 FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'video' AND column_name = 'title'
    AND data_type IN ('char', 'varchar', 'tinytext', 'text')
), 'ALTER TABLE video MODIFY COLUMN title MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''标题/完整文案''', 'SELECT 1');
PREPARE video_title_migration FROM @video_title_ddl;
EXECUTE video_title_migration;
DEALLOCATE PREPARE video_title_migration;
