SET @speech_role_ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='llm_model' AND column_name='audio_active'),
 'SELECT 1', 'ALTER TABLE llm_model ADD COLUMN audio_active TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''独立语音转写模型''');
PREPARE speech_role_migration FROM @speech_role_ddl;
EXECUTE speech_role_migration;
DEALLOCATE PREPARE speech_role_migration;
SET @speech_filter_ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='llm_provider' AND column_name='model_filter'),
 'SELECT 1', 'ALTER TABLE llm_provider ADD COLUMN model_filter MEDIUMTEXT NULL COMMENT ''仅接入指定模型，JSON 数组''');
PREPARE speech_filter_migration FROM @speech_filter_ddl;
EXECUTE speech_filter_migration;
DEALLOCATE PREPARE speech_filter_migration;
SET @speech_label_ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='video_analysis' AND column_name='audio_model_name'),
 'SELECT 1', 'ALTER TABLE video_analysis ADD COLUMN audio_model_name MEDIUMTEXT NULL COMMENT ''实际语音转写模型''');
PREPARE speech_label_migration FROM @speech_label_ddl;
EXECUTE speech_label_migration;
DEALLOCATE PREPARE speech_label_migration;
