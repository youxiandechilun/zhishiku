-- 已有数据库的内容字段扩容；MySQL 8.0.13+，不截断记录，不改标识、状态和业务限长。
-- 每张表只执行一次必要的 ALTER；已是 MEDIUMTEXT / LONGTEXT 的列保持不动，可重复执行。

SET @text_capacity_ddl = (
  SELECT COALESCE(CONCAT('ALTER TABLE `creator` ', GROUP_CONCAT(CASE column_name
    WHEN 'nickname' THEN 'MODIFY COLUMN `nickname` MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''昵称'''
    WHEN 'unique_id' THEN 'MODIFY COLUMN `unique_id` MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''抖音号'''
    WHEN 'signature' THEN 'MODIFY COLUMN `signature` MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''简介'''
    WHEN 'ip_location' THEN 'MODIFY COLUMN `ip_location` MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''IP 属地'''
    WHEN 'remark' THEN 'MODIFY COLUMN `remark` MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''备注'''
  END ORDER BY ordinal_position SEPARATOR ', ')), 'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'creator'
    AND column_name IN ('nickname','unique_id','signature','ip_location','remark')
    AND data_type IN ('char','varchar','tinytext','text')
);
PREPARE text_capacity_migration FROM @text_capacity_ddl;
EXECUTE text_capacity_migration;
DEALLOCATE PREPARE text_capacity_migration;

SET @text_capacity_ddl = (
  SELECT COALESCE(CONCAT('ALTER TABLE `video` ', GROUP_CONCAT(CASE column_name
    WHEN 'media_urls' THEN 'MODIFY COLUMN `media_urls` MEDIUMTEXT NULL COMMENT ''视频/图片下载地址（JSON 数组）'''
    WHEN 'music_info' THEN 'MODIFY COLUMN `music_info` MEDIUMTEXT NULL COMMENT ''配乐信息与在线播放地址（JSON）'''
  END ORDER BY ordinal_position SEPARATOR ', ')), 'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'video'
    AND column_name IN ('media_urls','music_info')
    AND data_type IN ('char','varchar','tinytext','text')
);
PREPARE text_capacity_migration FROM @text_capacity_ddl;
EXECUTE text_capacity_migration;
DEALLOCATE PREPARE text_capacity_migration;

SET @text_capacity_ddl = (
  SELECT COALESCE(CONCAT('ALTER TABLE `video_analysis` ', GROUP_CONCAT(CASE column_name
    WHEN 'summary' THEN 'MODIFY COLUMN `summary` MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''一句话总结'''
    WHEN 'topic' THEN 'MODIFY COLUMN `topic` MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''主题'''
    WHEN 'tags' THEN 'MODIFY COLUMN `tags` MEDIUMTEXT NOT NULL DEFAULT (''[]'') COMMENT ''标签（JSON 数组）'''
    WHEN 'model_name' THEN 'MODIFY COLUMN `model_name` MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''模型'''
  END ORDER BY ordinal_position SEPARATOR ', ')), 'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'video_analysis'
    AND column_name IN ('summary','topic','tags','model_name')
    AND data_type IN ('char','varchar','tinytext','text')
);
PREPARE text_capacity_migration FROM @text_capacity_ddl;
EXECUTE text_capacity_migration;
DEALLOCATE PREPARE text_capacity_migration;

SET @text_capacity_ddl = (
  SELECT COALESCE(CONCAT('ALTER TABLE `skill` ', GROUP_CONCAT(CASE column_name
    WHEN 'description' THEN 'MODIFY COLUMN `description` MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''简介/适用场景'''
    WHEN 'tags' THEN 'MODIFY COLUMN `tags` MEDIUMTEXT NOT NULL DEFAULT (''[]'') COMMENT ''标签（JSON 数组）'''
    WHEN 'model_name' THEN 'MODIFY COLUMN `model_name` MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''提炼模型'''
    WHEN 'directions' THEN 'MODIFY COLUMN `directions` MEDIUMTEXT NULL COMMENT ''蒸馏方向 JSON'''
  END ORDER BY ordinal_position SEPARATOR ', ')), 'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'skill'
    AND column_name IN ('description','tags','model_name','directions')
    AND data_type IN ('char','varchar','tinytext','text')
);
PREPARE text_capacity_migration FROM @text_capacity_ddl;
EXECUTE text_capacity_migration;
DEALLOCATE PREPARE text_capacity_migration;

SET @text_capacity_ddl = (
  SELECT COALESCE(CONCAT('ALTER TABLE `skill_source` ', GROUP_CONCAT(CASE column_name
    WHEN 'source_creator' THEN 'MODIFY COLUMN `source_creator` MEDIUMTEXT NULL'
  END ORDER BY ordinal_position SEPARATOR ', ')), 'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'skill_source'
    AND column_name IN ('source_creator')
    AND data_type IN ('char','varchar','tinytext','text')
);
PREPARE text_capacity_migration FROM @text_capacity_ddl;
EXECUTE text_capacity_migration;
DEALLOCATE PREPARE text_capacity_migration;

SET @text_capacity_ddl = (
  SELECT COALESCE(CONCAT('ALTER TABLE `douyin_account` ', GROUP_CONCAT(CASE column_name
    WHEN 'name' THEN 'MODIFY COLUMN `name` MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''昵称'''
    WHEN 'last_error' THEN 'MODIFY COLUMN `last_error` MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''最近错误'''
  END ORDER BY ordinal_position SEPARATOR ', ')), 'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'douyin_account'
    AND column_name IN ('name','last_error')
    AND data_type IN ('char','varchar','tinytext','text')
);
PREPARE text_capacity_migration FROM @text_capacity_ddl;
EXECUTE text_capacity_migration;
DEALLOCATE PREPARE text_capacity_migration;

SET @text_capacity_ddl = (
  SELECT COALESCE(CONCAT('ALTER TABLE `task` ', GROUP_CONCAT(CASE column_name
    WHEN 'title' THEN 'MODIFY COLUMN `title` MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''标题'''
    WHEN 'stage' THEN 'MODIFY COLUMN `stage` MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''当前阶段'''
    WHEN 'payload' THEN 'MODIFY COLUMN `payload` MEDIUMTEXT NULL COMMENT ''参数（JSON）'''
    WHEN 'result' THEN 'MODIFY COLUMN `result` MEDIUMTEXT NULL COMMENT ''结果（JSON）'''
    WHEN 'error' THEN 'MODIFY COLUMN `error` MEDIUMTEXT NULL COMMENT ''错误信息'''
  END ORDER BY ordinal_position SEPARATOR ', ')), 'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'task'
    AND column_name IN ('title','stage','payload','result','error')
    AND data_type IN ('char','varchar','tinytext','text')
);
PREPARE text_capacity_migration FROM @text_capacity_ddl;
EXECUTE text_capacity_migration;
DEALLOCATE PREPARE text_capacity_migration;

SET @text_capacity_ddl = (
  SELECT COALESCE(CONCAT('ALTER TABLE `knowledge_entry` ', GROUP_CONCAT(CASE column_name
    WHEN 'path' THEN 'MODIFY COLUMN `path` MEDIUMTEXT NULL'
    WHEN 'description' THEN 'MODIFY COLUMN `description` MEDIUMTEXT NULL'
    WHEN 'tags' THEN 'MODIFY COLUMN `tags` MEDIUMTEXT NULL'
  END ORDER BY ordinal_position SEPARATOR ', ')), 'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'knowledge_entry'
    AND column_name IN ('path','description','tags')
    AND data_type IN ('char','varchar','tinytext','text')
);
PREPARE text_capacity_migration FROM @text_capacity_ddl;
EXECUTE text_capacity_migration;
DEALLOCATE PREPARE text_capacity_migration;

SET @text_capacity_ddl = (
  SELECT COALESCE(CONCAT('ALTER TABLE `llm_provider` ', GROUP_CONCAT(CASE column_name
    WHEN 'base_url' THEN 'MODIFY COLUMN `base_url` MEDIUMTEXT NOT NULL COMMENT ''接口地址'''
    WHEN 'api_key' THEN 'MODIFY COLUMN `api_key` MEDIUMTEXT NOT NULL COMMENT ''密钥'''
    WHEN 'remark' THEN 'MODIFY COLUMN `remark` MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''备注'''
  END ORDER BY ordinal_position SEPARATOR ', ')), 'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'llm_provider'
    AND column_name IN ('base_url','api_key','remark')
    AND data_type IN ('char','varchar','tinytext','text')
);
PREPARE text_capacity_migration FROM @text_capacity_ddl;
EXECUTE text_capacity_migration;
DEALLOCATE PREPARE text_capacity_migration;

SET @text_capacity_ddl = (
  SELECT COALESCE(CONCAT('ALTER TABLE `llm_model` ', GROUP_CONCAT(CASE column_name
    WHEN 'display_name' THEN 'MODIFY COLUMN `display_name` MEDIUMTEXT NOT NULL DEFAULT ('''') COMMENT ''显示名称'''
  END ORDER BY ordinal_position SEPARATOR ', ')), 'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'llm_model'
    AND column_name IN ('display_name')
    AND data_type IN ('char','varchar','tinytext','text')
);
PREPARE text_capacity_migration FROM @text_capacity_ddl;
EXECUTE text_capacity_migration;
DEALLOCATE PREPARE text_capacity_migration;

-- 模型标识保留完整唯一索引；只扩大较短的 VARCHAR，不缩短自定义的更宽字段。
SET @text_capacity_ddl = IF(EXISTS(
  SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='llm_model'
    AND column_name='model_id' AND data_type='varchar' AND character_maximum_length < 512
), 'ALTER TABLE llm_model MODIFY COLUMN model_id VARCHAR(512) NOT NULL COMMENT ''模型标识（接口返回）''', 'SELECT 1');
PREPARE text_capacity_migration FROM @text_capacity_ddl;
EXECUTE text_capacity_migration;
DEALLOCATE PREPARE text_capacity_migration;
