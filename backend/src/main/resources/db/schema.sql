-- 抖音博主视频蒸馏知识库 建表脚本（MySQL 8）
CREATE DATABASE IF NOT EXISTS zhishiku DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE zhishiku;

CREATE TABLE IF NOT EXISTS track (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    name        VARCHAR(64)  NOT NULL COMMENT '赛道名称',
    description VARCHAR(500) NOT NULL DEFAULT '' COMMENT '赛道说明',
    color       VARCHAR(16)  NOT NULL DEFAULT '#409EFF' COMMENT '标签颜色',
    sort        INT          NOT NULL DEFAULT 0 COMMENT '排序（小的在前）',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_track_name (name)
) ENGINE = InnoDB COMMENT = '赛道';

CREATE TABLE IF NOT EXISTS creator (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    sec_user_id     VARCHAR(128) NOT NULL COMMENT '抖音 sec_user_id',
    homepage_url    VARCHAR(500) NOT NULL DEFAULT '' COMMENT '主页链接',
    track_id        BIGINT       NULL COMMENT '所属赛道',
    nickname        MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT '昵称',
    unique_id       MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT '抖音号',
    avatar          VARCHAR(255) NOT NULL DEFAULT '' COMMENT '头像（本地相对路径）',
    signature       MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT '简介',
    follower_count  BIGINT       NOT NULL DEFAULT 0 COMMENT '粉丝数',
    total_favorited BIGINT       NOT NULL DEFAULT 0 COMMENT '获赞数',
    aweme_count     INT          NOT NULL DEFAULT 0 COMMENT '作品数',
    ip_location     MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT 'IP 属地',
    remark          MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT '备注',
    fetch_status    VARCHAR(16)  NOT NULL DEFAULT 'pending' COMMENT '拉取状态 pending/fetching/done/failed',
    last_fetch_time DATETIME     NULL COMMENT '最近拉取时间',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_creator_sec (sec_user_id),
    KEY idx_creator_track (track_id)
) ENGINE = InnoDB COMMENT = '博主';

CREATE TABLE IF NOT EXISTS video (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    aweme_id        VARCHAR(32)  NOT NULL COMMENT '抖音作品 ID',
    creator_id      BIGINT       NOT NULL COMMENT '博主',
    title           MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT '标题/完整文案',
    cover           VARCHAR(255) NOT NULL DEFAULT '' COMMENT '封面（本地相对路径）',
    duration        DOUBLE       NOT NULL DEFAULT 0 COMMENT '时长（秒）',
    image_post      TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否图文作品',
    digg_count      BIGINT       NOT NULL DEFAULT 0 COMMENT '点赞',
    comment_count   BIGINT       NOT NULL DEFAULT 0 COMMENT '评论',
    collect_count   BIGINT       NOT NULL DEFAULT 0 COMMENT '收藏',
    share_count     BIGINT       NOT NULL DEFAULT 0 COMMENT '分享',
    publish_time    DATETIME     NULL COMMENT '发布时间',
    media_urls      MEDIUMTEXT   NULL COMMENT '视频/图片下载地址（JSON 数组）',
    music_info      MEDIUMTEXT   NULL COMMENT '配乐信息与在线播放地址（JSON）',
    local_path      VARCHAR(255) NOT NULL DEFAULT '' COMMENT '本地视频（相对路径）',
    analysis_status VARCHAR(16)  NOT NULL DEFAULT 'none' COMMENT '分析状态 none/queued/running/done/failed',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_video_aweme (aweme_id),
    KEY idx_video_creator (creator_id)
) ENGINE = InnoDB COMMENT = '视频';

CREATE TABLE IF NOT EXISTS video_analysis (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    video_id      BIGINT       NOT NULL COMMENT '视频',
    content       LONGTEXT     NULL COMMENT '分析报告（Markdown）',
    summary       MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT '一句话总结',
    topic         MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT '主题',
    tags          MEDIUMTEXT   NOT NULL DEFAULT ('[]') COMMENT '标签（JSON 数组）',
    hook_score    DOUBLE       NULL COMMENT '钩子强度 1-10',
    used_audio    TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否使用了音轨',
    audio_status  VARCHAR(32)  NOT NULL DEFAULT 'legacy' COMMENT '音频识别状态',
    transcript    LONGTEXT     NULL COMMENT '经过音频识别步骤得到的语音转写',
    audio_model_name MEDIUMTEXT NULL COMMENT '实际语音转写模型',
    frame_count   INT          NOT NULL DEFAULT 0 COMMENT '使用的帧数',
    model_name    MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT '模型',
    input_tokens  INT          NOT NULL DEFAULT 0 COMMENT '输入 token',
    output_tokens INT          NOT NULL DEFAULT 0 COMMENT '输出 token',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_analysis_video (video_id)
) ENGINE = InnoDB COMMENT = '单视频分析报告';

CREATE TABLE IF NOT EXISTS skill (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    creator_id  BIGINT       NULL COMMENT '归属博主，赛道和融合 Skill 可为空',
    track_id    BIGINT       NULL COMMENT '归属赛道',
    scope       VARCHAR(24)  NOT NULL DEFAULT 'focused' COMMENT 'focused/creator/track/fusion',
    directions  MEDIUMTEXT   NULL COMMENT '蒸馏方向 JSON',
    source_snapshot LONGTEXT NULL COMMENT '输入材料与覆盖情况快照',
    source_task_id BIGINT     NULL COMMENT '产出该 Skill 的任务，用于恢复去重',
    name        VARCHAR(128) NOT NULL DEFAULT '' COMMENT '名称',
    description MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT '简介/适用场景',
    tags        MEDIUMTEXT   NOT NULL DEFAULT ('[]') COMMENT '标签（JSON 数组）',
    content     LONGTEXT     NULL COMMENT '正文（Markdown）',
    model_name  MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT '提炼模型',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_skill_creator (creator_id),
    KEY idx_skill_track (track_id),
    UNIQUE KEY uk_skill_source_task (source_task_id)
) ENGINE = InnoDB COMMENT = '技能（知识库条目）';

CREATE TABLE IF NOT EXISTS skill_video (
    skill_id BIGINT NOT NULL COMMENT '技能',
    video_id BIGINT NOT NULL COMMENT '来源视频',
    PRIMARY KEY (skill_id, video_id),
    KEY idx_sv_video (video_id)
) ENGINE = InnoDB COMMENT = '技能来源视频';

CREATE TABLE IF NOT EXISTS skill_source (
    skill_id BIGINT NOT NULL,
    source_skill_id BIGINT NOT NULL,
    source_name VARCHAR(128) NOT NULL,
    source_scope VARCHAR(24) NULL,
    source_creator MEDIUMTEXT NULL,
    source_track VARCHAR(128) NULL,
    PRIMARY KEY (skill_id, source_skill_id),
    KEY idx_skill_source_parent (source_skill_id)
) ENGINE = InnoDB COMMENT = 'Skill 蒸馏来源，删除上游后保留快照';

CREATE TABLE IF NOT EXISTS creation (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    skill_id    BIGINT       NOT NULL COMMENT '使用的技能',
    topic       VARCHAR(500) NOT NULL DEFAULT '' COMMENT '选题',
    requirement VARCHAR(2000) NOT NULL DEFAULT '' COMMENT '补充要求',
    content     LONGTEXT     NULL COMMENT '生成内容（Markdown）',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_creation_skill (skill_id)
) ENGINE = InnoDB COMMENT = '创作记录';

CREATE TABLE IF NOT EXISTS llm_provider (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    name        VARCHAR(64)  NOT NULL COMMENT '供应商名称',
    protocol    VARCHAR(16)  NOT NULL DEFAULT 'chat' COMMENT '协议 chat/responses/anthropic',
    base_url    MEDIUMTEXT   NOT NULL COMMENT '接口地址',
    api_key     MEDIUMTEXT   NOT NULL COMMENT '密钥',
    model_filter MEDIUMTEXT  NULL COMMENT '仅接入指定模型，JSON 数组',
    remark      MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT '备注',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id)
) ENGINE = InnoDB COMMENT = '模型供应商';

CREATE TABLE IF NOT EXISTS llm_model (
    id                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    provider_id       BIGINT       NOT NULL COMMENT '供应商',
    model_id          VARCHAR(512) NOT NULL COMMENT '模型标识（接口返回）',
    display_name      MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT '显示名称',
    supports_vision   TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '支持图片',
    supports_audio    TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '支持音频',
    context_length    INT          NOT NULL DEFAULT 128000 COMMENT '上下文长度',
    max_output_tokens INT          NOT NULL DEFAULT 8192 COMMENT '最大输出',
    max_images        INT          NOT NULL DEFAULT 30 COMMENT '单次最多图片数',
    temperature       DOUBLE       NOT NULL DEFAULT 0.7 COMMENT '温度',
    active            TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否为全局启用模型',
    audio_active      TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '独立语音转写模型',
    create_time       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_model (provider_id, model_id)
) ENGINE = InnoDB COMMENT = '模型';

CREATE TABLE IF NOT EXISTS douyin_account (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    name           MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT '昵称',
    uid            VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '抖音 uid',
    avatar         VARCHAR(255) NOT NULL DEFAULT '' COMMENT '头像（本地相对路径）',
    state_file     VARCHAR(255) NOT NULL DEFAULT '' COMMENT '登录态文件',
    status         VARCHAR(16)  NOT NULL DEFAULT 'valid' COMMENT '登录状态 valid/invalid',
    enabled        TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否启用',
    use_count      INT          NOT NULL DEFAULT 0 COMMENT '使用次数',
    last_used_time DATETIME     NULL COMMENT '最近使用时间',
    last_error     MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT '最近错误',
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id)
) ENGINE = InnoDB COMMENT = '抖音账号';

CREATE TABLE IF NOT EXISTS task (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    type          VARCHAR(32)  NOT NULL COMMENT '类型 fetch_creator/analyze_video/distill_skill/distill_auto',
    title         MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT '标题',
    status        VARCHAR(16)  NOT NULL DEFAULT 'pending' COMMENT '状态 pending/running/success/failed/canceled',
    progress      INT          NOT NULL DEFAULT 0 COMMENT '进度 0-100',
    stage         MEDIUMTEXT   NOT NULL DEFAULT ('') COMMENT '当前阶段',
    creator_id    BIGINT       NULL COMMENT '关联博主',
    video_id      BIGINT       NULL COMMENT '关联视频',
    payload       MEDIUMTEXT   NULL COMMENT '参数（JSON）',
    available_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最早执行时间，依赖未完成时延后',
    result        MEDIUMTEXT   NULL COMMENT '结果（JSON）',
    error         MEDIUMTEXT   NULL COMMENT '错误信息',
    logs          LONGTEXT     NULL COMMENT '运行日志',
    input_tokens  INT          NOT NULL DEFAULT 0 COMMENT '输入 token',
    output_tokens INT          NOT NULL DEFAULT 0 COMMENT '输出 token',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    start_time    DATETIME     NULL COMMENT '开始时间',
    finish_time   DATETIME     NULL COMMENT '结束时间',
    PRIMARY KEY (id),
    KEY idx_task_status (status),
    KEY idx_task_creator (creator_id)
) ENGINE = InnoDB COMMENT = '任务';

CREATE TABLE IF NOT EXISTS sys_setting (
    setting_key   VARCHAR(64)  NOT NULL COMMENT '键',
    setting_value VARCHAR(500) NOT NULL DEFAULT '' COMMENT '值',
    PRIMARY KEY (setting_key)
) ENGINE = InnoDB COMMENT = '系统参数';

CREATE TABLE IF NOT EXISTS knowledge_entry (
    entry_key VARCHAR(80) NOT NULL,
    entry_kind VARCHAR(16) NOT NULL,
    path MEDIUMTEXT NULL,
    title VARCHAR(128) NULL,
    description MEDIUMTEXT NULL,
    tags MEDIUMTEXT NULL,
    content LONGTEXT NULL,
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (entry_key)
) ENGINE=InnoDB COMMENT='知识库自建文档、空目录和持久化布局';

INSERT IGNORE INTO knowledge_entry (entry_key, entry_kind) VALUES ('workspace-lock', 'lock');
