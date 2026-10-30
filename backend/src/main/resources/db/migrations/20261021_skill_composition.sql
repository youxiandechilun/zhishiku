-- 可重复执行；既有 Skill、报告与创作记录保留。
ALTER TABLE skill MODIFY COLUMN creator_id BIGINT NULL COMMENT '归属博主，赛道和融合 Skill 可为空';
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='skill' AND column_name='track_id')=0,
 'ALTER TABLE skill ADD COLUMN track_id BIGINT NULL', 'SELECT 1');
PREPARE migration FROM @ddl; EXECUTE migration; DEALLOCATE PREPARE migration;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='skill' AND column_name='scope')=0,
 'ALTER TABLE skill ADD COLUMN scope VARCHAR(24) NOT NULL DEFAULT ''focused''', 'SELECT 1');
PREPARE migration FROM @ddl; EXECUTE migration; DEALLOCATE PREPARE migration;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='skill' AND column_name='directions')=0,
 'ALTER TABLE skill ADD COLUMN directions TEXT NULL', 'SELECT 1');
PREPARE migration FROM @ddl; EXECUTE migration; DEALLOCATE PREPARE migration;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='skill' AND column_name='source_snapshot')=0,
 'ALTER TABLE skill ADD COLUMN source_snapshot LONGTEXT NULL', 'SELECT 1');
PREPARE migration FROM @ddl; EXECUTE migration; DEALLOCATE PREPARE migration;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='skill' AND column_name='source_task_id')=0,
 'ALTER TABLE skill ADD COLUMN source_task_id BIGINT NULL, ADD UNIQUE KEY uk_skill_source_task (source_task_id)', 'SELECT 1');
PREPARE migration FROM @ddl; EXECUTE migration; DEALLOCATE PREPARE migration;
CREATE TABLE IF NOT EXISTS skill_source (
 skill_id BIGINT NOT NULL, source_skill_id BIGINT NOT NULL, source_name VARCHAR(128) NOT NULL,
 source_scope VARCHAR(24) NULL, source_creator VARCHAR(128) NULL, source_track VARCHAR(128) NULL,
 PRIMARY KEY(skill_id, source_skill_id), KEY idx_skill_source_parent(source_skill_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Skill 蒸馏来源';
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='task' AND column_name='available_time')=0,
 'ALTER TABLE task ADD COLUMN available_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP', 'SELECT 1');
PREPARE migration FROM @ddl; EXECUTE migration; DEALLOCATE PREPARE migration;
