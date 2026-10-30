package com.zhishiku.common.constant;

/**
 * 任务类型
 */
public final class TaskType {
    /** 拉取博主信息与视频列表 */
    public static final String FETCH_CREATOR = "fetch_creator";
    /** 单视频分析 */
    public static final String ANALYZE_VIDEO = "analyze_video";
    /** 选定视频提炼技能 */
    public static final String DISTILL_SKILL = "distill_skill";
    /** 按主题自动分组后批量提炼 */
    public static final String DISTILL_AUTO = "distill_auto";
    public static final String COMPOSE_SKILL = "compose_skill";

    private TaskType() {
    }
}
