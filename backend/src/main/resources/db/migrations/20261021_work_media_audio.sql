-- 在已选择知识库数据库的连接中执行；保留现有作品、报告与知识库。
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'video' AND column_name = 'music_info') = 0,
  'ALTER TABLE video ADD COLUMN music_info TEXT NULL COMMENT ''配乐信息与在线播放地址（JSON）''', 'SELECT 1');
PREPARE migration FROM @ddl;
EXECUTE migration;
DEALLOCATE PREPARE migration;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'video_analysis' AND column_name = 'audio_status') = 0,
  'ALTER TABLE video_analysis ADD COLUMN audio_status VARCHAR(32) NOT NULL DEFAULT ''legacy'' COMMENT ''音频识别状态''', 'SELECT 1');
PREPARE migration FROM @ddl;
EXECUTE migration;
DEALLOCATE PREPARE migration;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'video_analysis' AND column_name = 'transcript') = 0,
  'ALTER TABLE video_analysis ADD COLUMN transcript LONGTEXT NULL COMMENT ''经过音频识别步骤得到的语音转写''', 'SELECT 1');
PREPARE migration FROM @ddl;
EXECUTE migration;
DEALLOCATE PREPARE migration;
