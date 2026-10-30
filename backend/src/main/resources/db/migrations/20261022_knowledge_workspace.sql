CREATE TABLE IF NOT EXISTS knowledge_entry (
    entry_key VARCHAR(80) NOT NULL,
    entry_kind VARCHAR(16) NOT NULL,
    path VARCHAR(1024) NULL,
    title VARCHAR(128) NULL,
    description TEXT NULL,
    tags TEXT NULL,
    content LONGTEXT NULL,
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (entry_key)
) ENGINE=InnoDB COMMENT='知识库自建文档、空目录和持久化布局';

INSERT IGNORE INTO knowledge_entry (entry_key, entry_kind) VALUES ('workspace-lock', 'lock');
